package com.hpp.accountantpro.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.Blob;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * المحرك العام للصور (المرحلة S.4):
 * - يحفظ الصور محلياً بشكل دائم داخل filesDir/media/{mediaId}.jpg لتفادي اختفاء روابط content:// المؤقتة.
 * - يضغط الصور بأقل حجم وجودة مناسبة (~12-28 KB، حد أقصى 360px) للرفع السريع في Firestore كـ Blob.
 * - يرفع الصور إلى companies/{companyId}/media/{mediaId} ويستوردها تلقائياً على أي جهاز آخر.
 */
public final class ImageMediaManager {

    private static final String TAG = "ImageMediaManager";
    private static final String MEDIA_DIR = "media";
    private static final String COL_COMPANIES = "companies";
    private static final String COL_MEDIA = "media";

    public static final int MAX_DIMENSION_PX = 360;
    public static final int PRIMARY_JPEG_QUALITY = 48;
    public static final int FALLBACK_JPEG_QUALITY = 35;
    public static final int TARGET_SOFT_BYTES = 45 * 1024; // 45 KB

    public static final String MEDIA_COMPANY_LOGO = "company_logo";
    public static final String MEDIA_COMPANY_STAMP = "company_stamp";
    public static final String MEDIA_COMPANY_SIGNATURE = "company_signature";

    private static final ExecutorService IO_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final class UiThread {
        static final Handler HANDLER = new Handler(Looper.getMainLooper());
    }
    private static final Set<String> IN_FLIGHT_DOWNLOADS = Collections.synchronizedSet(new HashSet<>());

    // P2-5: كاش ديناميكي (maxMemory/16 بحد 2–8MB)
    private static int computeMemoryCacheKiB() {
        long kib = Runtime.getRuntime().maxMemory() / 16L / 1024L;
        return (int) Math.min(Math.max(kib, 2 * 1024L), 8 * 1024L);
    }
    private static final LruCache<String, Bitmap> MEMORY_CACHE = new LruCache<String, Bitmap>(computeMemoryCacheKiB()) {
        @Override
        protected int sizeOf(@NonNull String key, @NonNull Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };

    private ImageMediaManager() {}

    public static class MediaResult {
        @NonNull public final String localPath;
        @NonNull public final String mediaId;
        @NonNull public final String hash;
        public final int sizeBytes;

        public MediaResult(@NonNull String localPath, @NonNull String mediaId, @NonNull String hash, int sizeBytes) {
            this.localPath = localPath;
            this.mediaId = mediaId;
            this.hash = hash;
            this.sizeBytes = sizeBytes;
        }
    }

    public interface DownloadCallback {
        void onDone(@Nullable String localPath, @Nullable String hash);
    }

    @NonNull
    public static String buildProductMediaId(@NonNull String productId) {
        return "prod_" + productId.trim();
    }

    @NonNull
    public static String buildCompanyMediaId(@NonNull String type) {
        String clean = type.trim().toLowerCase(Locale.ROOT);
        if (clean.startsWith("company_")) return clean;
        return "company_" + clean;
    }

    public static int calculateSampleSize(int rawWidth, int rawHeight, int maxDim) {
        int inSampleSize = 1;
        if (rawWidth <= 0 || rawHeight <= 0 || maxDim <= 0) return 1;
        while ((rawWidth / (inSampleSize * 2)) >= maxDim || (rawHeight / (inSampleSize * 2)) >= maxDim) {
            inSampleSize *= 2;
        }
        return inSampleSize;
    }

    public static int selectAdaptiveJpegQuality(int firstPassBytes) {
        return firstPassBytes > TARGET_SOFT_BYTES ? FALLBACK_JPEG_QUALITY : PRIMARY_JPEG_QUALITY;
    }

    @NonNull
    public static String computeSha256Hex(@Nullable byte[] data) {
        if (data == null || data.length == 0) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(data.length);
        }
    }

    @NonNull
    public static File getMediaDir(@NonNull Context context) {
        File dir = new File(context.getApplicationContext().getFilesDir(), MEDIA_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    @NonNull
    public static File getLocalMediaFile(@NonNull Context context, @NonNull String mediaId) {
        String safe = mediaId.replaceAll("[^A-Za-z0-9_-]", "_");
        return new File(getMediaDir(context), safe + ".jpg");
    }

    /**
     * يقرأ الصورة من أي Uri (معرض أو كاميرا)، يصغّرها ويضغطها بأقل جودة مقبولة على خلفية بيضاء،
     * ويحفظها دائماً في filesDir/media/{mediaId}.jpg.
     */
    @Nullable
    public static MediaResult persistCompressedImageFromUri(@NonNull Context context,
                                                            @NonNull Uri sourceUri,
                                                            @NonNull String mediaId) {
        Context appCtx = context.getApplicationContext();
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = appCtx.getContentResolver().openInputStream(sourceUri)) {
                if (is == null) return null;
                BitmapFactory.decodeStream(is, null, bounds);
            }

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX);
            decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;

            Bitmap decoded;
            try (InputStream is = appCtx.getContentResolver().openInputStream(sourceUri)) {
                if (is == null) return null;
                decoded = BitmapFactory.decodeStream(is, null, decodeOpts);
            }
            if (decoded == null) return null;

            int w = decoded.getWidth();
            int h = decoded.getHeight();
            int targetW = w;
            int targetH = h;
            if (w > MAX_DIMENSION_PX || h > MAX_DIMENSION_PX) {
                float scale = Math.min((float) MAX_DIMENSION_PX / w, (float) MAX_DIMENSION_PX / h);
                targetW = Math.max(1, Math.round(w * scale));
                targetH = Math.max(1, Math.round(h * scale));
            }

            Bitmap scaled = (targetW != w || targetH != h)
                    ? Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                    : decoded;

            // خلفية بيضاء لمنع تحوّل شفافية PNG (الشعار/الختم/التوقيع) إلى أسود عند التحويل لـ JPEG
            Bitmap flattened = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(flattened);
            canvas.drawColor(Color.WHITE);
            canvas.drawBitmap(scaled, 0f, 0f, null);

            if (scaled != decoded) scaled.recycle();
            decoded.recycle();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            flattened.compress(Bitmap.CompressFormat.JPEG, PRIMARY_JPEG_QUALITY, baos);
            byte[] bytes = baos.toByteArray();

            int adaptiveQ = selectAdaptiveJpegQuality(bytes.length);
            if (adaptiveQ != PRIMARY_JPEG_QUALITY) {
                baos.reset();
                flattened.compress(Bitmap.CompressFormat.JPEG, adaptiveQ, baos);
                bytes = baos.toByteArray();
            }

            File dest = getLocalMediaFile(appCtx, mediaId);
            try (FileOutputStream fos = new FileOutputStream(dest)) {
                fos.write(bytes);
                fos.flush();
            }

            String hash = computeSha256Hex(bytes);
            MEMORY_CACHE.put(dest.getAbsolutePath(), flattened);
            MEMORY_CACHE.put(mediaId, flattened);

            return new MediaResult(dest.getAbsolutePath(), mediaId, hash, bytes.length);
        } catch (Throwable t) {
            Log.w(TAG, "persistCompressedImageFromUri failed: " + t.getMessage());
            return null;
        }
    }

    /**
     * يرفع ملف الصورة المضغوط إلى companies/{companyId}/media/{mediaId} كـ Blob في الخلفية.
     */
    public static void uploadMediaAsync(@NonNull Context context,
                                        @Nullable String mediaId,
                                        @NonNull String category,
                                        @Nullable String localPath,
                                        @Nullable String expectedHash) {
        if (mediaId == null || mediaId.trim().isEmpty() || localPath == null || localPath.trim().isEmpty()) return;
        final Context appCtx = context.getApplicationContext();
        final PrefsManager prefs = PrefsManager.getInstance(appCtx);
        final String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        final String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if ("GUEST".equals(authType) || companyId.trim().isEmpty()) return;

        IO_EXECUTOR.execute(() -> {
            try {
                File file = resolveReadableFile(appCtx, localPath, mediaId);
                if (file == null || !file.exists() || file.length() <= 0) return;

                byte[] bytes = readAllBytes(file);
                if (bytes.length == 0 || bytes.length > 750 * 1024) return;
                String hash = (expectedHash != null && !expectedHash.isEmpty()) ? expectedHash : computeSha256Hex(bytes);

                FirebaseFirestore db = FirebaseFirestore.getInstance();
                DocumentReference mediaRef = db.collection(COL_COMPANIES)
                        .document(companyId)
                        .collection(COL_MEDIA)
                        .document(mediaId);

                Map<String, Object> doc = new HashMap<>();
                doc.put("mediaId", mediaId);
                doc.put("category", category);
                doc.put("hash", hash);
                doc.put("mimeType", "image/jpeg");
                doc.put("sizeBytes", bytes.length);
                doc.put("data", Blob.fromBytes(bytes));
                doc.put("deviceId", DeviceInfoHelper.getOrCreateDeviceId(appCtx));
                doc.put("serverUpdatedAt", FieldValue.serverTimestamp());

                DocumentReference beaconRef = db.collection(COL_COMPANIES)
                        .document(companyId)
                        .collection("sync_beacons")
                        .document("master");
                Map<String, Object> beacon = new HashMap<>();
                beacon.put("masterVer", FieldValue.increment(1));
                beacon.put("lastDeviceId", DeviceInfoHelper.getOrCreateDeviceId(appCtx));
                beacon.put("serverUpdatedAt", FieldValue.serverTimestamp());

                WriteBatch batch = db.batch();
                batch.set(mediaRef, doc, SetOptions.merge());
                batch.set(beaconRef, beacon, SetOptions.merge());
                batch.commit()
                        .addOnFailureListener(e -> Log.w(TAG, "Media upload queued/failed (" + mediaId + "): " + e.getMessage()));
            } catch (Throwable t) {
                Log.w(TAG, "uploadMediaAsync error: " + t.getMessage());
            }
        });
    }

    /**
     * يحمّل صورة من السحابة إلى filesDir/media/{mediaId}.jpg إذا لم تكن موجودة محلياً أو تغيّرت بصمتها.
     */
    public static void downloadMediaAsync(@NonNull Context context,
                                          @Nullable String mediaId,
                                          @Nullable String expectedHash,
                                          @Nullable DownloadCallback callback) {
        if (mediaId == null || mediaId.trim().isEmpty()) {
            if (callback != null) UiThread.HANDLER.post(() -> callback.onDone(null, null));
            return;
        }
        final Context appCtx = context.getApplicationContext();
        final File localFile = getLocalMediaFile(appCtx, mediaId);

        IO_EXECUTOR.execute(() -> {
            // إذا كان الملف موجوداً محلياً ومطابقاً للبصمة (أو بدون بصمة متوقعة) -> 0 قراءات سحابية
            if (localFile.exists() && localFile.length() > 0) {
                if (expectedHash == null || expectedHash.trim().isEmpty()) {
                    if (callback != null) UiThread.HANDLER.post(() -> callback.onDone(localFile.getAbsolutePath(), null));
                    return;
                }
                String localHash = computeSha256Hex(readAllBytes(localFile));
                if (expectedHash.equals(localHash)) {
                    if (callback != null) UiThread.HANDLER.post(() -> callback.onDone(localFile.getAbsolutePath(), localHash));
                    return;
                }
            }

            PrefsManager prefs = PrefsManager.getInstance(appCtx);
            String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
            String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
            if ("GUEST".equals(authType) || companyId.trim().isEmpty()) {
                if (callback != null) UiThread.HANDLER.post(() -> callback.onDone(null, null));
                return;
            }

            if (!IN_FLIGHT_DOWNLOADS.add(mediaId)) {
                return;
            }

            try {
                FirebaseFirestore.getInstance()
                        .collection(COL_COMPANIES)
                        .document(companyId)
                        .collection(COL_MEDIA)
                        .document(mediaId)
                        .get()
                        .addOnSuccessListener(snap -> IO_EXECUTOR.execute(() -> {
                            try {
                                if (snap != null && snap.exists()) {
                                    Blob blob = snap.getBlob("data");
                                    if (blob != null) {
                                        byte[] bytes = blob.toBytes();
                                        if (bytes.length > 0) {
                                            try (FileOutputStream fos = new FileOutputStream(localFile)) {
                                                fos.write(bytes);
                                                fos.flush();
                                            }
                                            String downloadedHash = snap.getString("hash");
                                            if (downloadedHash == null || downloadedHash.isEmpty()) {
                                                downloadedHash = computeSha256Hex(bytes);
                                            }
                                            MEMORY_CACHE.remove(localFile.getAbsolutePath());
                                            MEMORY_CACHE.remove(mediaId);
                                            final String finalHash = downloadedHash;
                                            if (callback != null) {
                                                UiThread.HANDLER.post(() -> callback.onDone(localFile.getAbsolutePath(), finalHash));
                                            }
                                            return;
                                        }
                                    }
                                }
                                if (callback != null) UiThread.HANDLER.post(() -> callback.onDone(null, null));
                            } catch (Throwable t) {
                                Log.w(TAG, "Save downloaded media failed: " + t.getMessage());
                                if (callback != null) UiThread.HANDLER.post(() -> callback.onDone(null, null));
                            } finally {
                                IN_FLIGHT_DOWNLOADS.remove(mediaId);
                            }
                        }))
                        .addOnFailureListener(e -> {
                            IN_FLIGHT_DOWNLOADS.remove(mediaId);
                            if (callback != null) UiThread.HANDLER.post(() -> callback.onDone(null, null));
                        });
            } catch (Throwable t) {
                IN_FLIGHT_DOWNLOADS.remove(mediaId);
                if (callback != null) UiThread.HANDLER.post(() -> callback.onDone(null, null));
            }
        });
    }

    /**
     * عرض موحّد للصورة داخل ImageView:
     * 1) من الذاكرة السريعة LruCache،
     * 2) من الملف الدائم المحلي (أو المسار الدائم)،
     * 3) تنزيل فوري من Firestore عبر mediaId إذا لم تكن محلياً (عند الدخول من جهاز آخر).
     */
    public static void loadIntoImageView(@NonNull Context context,
                                         @NonNull ImageView imageView,
                                         @Nullable String localPath,
                                         @Nullable String mediaId,
                                         @Nullable String expectedHash,
                                         @DrawableRes int placeholderRes,
                                         boolean clearPaddingOnImage) {
        final String tagKey = (mediaId != null && !mediaId.trim().isEmpty())
                ? mediaId.trim()
                : (localPath != null ? localPath.trim() : "");
        imageView.setTag(tagKey);

        if (tagKey.isEmpty()) {
            imageView.setImageResource(placeholderRes);
            return;
        }

        Bitmap cached = MEMORY_CACHE.get(tagKey);
        if (cached != null && !cached.isRecycled()) {
            if (clearPaddingOnImage) imageView.setPadding(0, 0, 0, 0);
            imageView.setImageBitmap(cached);
            // فحص تحديث البصمة في الخلفية فقط إذا وُجد mediaId و expectedHash
            if (mediaId != null && !mediaId.isEmpty() && expectedHash != null && !expectedHash.isEmpty()) {
                downloadMediaAsync(context, mediaId, expectedHash, (newPath, h) -> {
                    if (newPath != null && tagKey.equals(imageView.getTag())) {
                        Bitmap refreshed = decodeLocalBitmap(newPath);
                        if (refreshed != null) {
                            MEMORY_CACHE.put(tagKey, refreshed);
                            if (clearPaddingOnImage) imageView.setPadding(0, 0, 0, 0);
                            imageView.setImageBitmap(refreshed);
                        }
                    }
                });
            }
            return;
        }

        File localFile = resolveReadableFile(context, localPath, mediaId);
        if (localFile != null && localFile.exists() && localFile.length() > 0) {
            Bitmap bmp = decodeLocalBitmap(localFile.getAbsolutePath());
            if (bmp != null) {
                MEMORY_CACHE.put(tagKey, bmp);
                if (clearPaddingOnImage) imageView.setPadding(0, 0, 0, 0);
                imageView.setImageBitmap(bmp);
                return;
            }
        }

        imageView.setImageResource(placeholderRes);

        if (mediaId != null && !mediaId.trim().isEmpty()) {
            downloadMediaAsync(context, mediaId.trim(), expectedHash, (downloadedPath, h) -> {
                if (downloadedPath == null || !tagKey.equals(imageView.getTag())) return;
                IO_EXECUTOR.execute(() -> {
                    Bitmap bmp = decodeLocalBitmap(downloadedPath);
                    if (bmp != null) {
                        MEMORY_CACHE.put(tagKey, bmp);
                        UiThread.HANDLER.post(() -> {
                            if (tagKey.equals(imageView.getTag())) {
                                if (clearPaddingOnImage) imageView.setPadding(0, 0, 0, 0);
                                imageView.setImageBitmap(bmp);
                            }
                        });
                    }
                });
            });
        }
    }

    public static void displayLocalFile(@NonNull ImageView imageView,
                                        @Nullable String localPath,
                                        @DrawableRes int placeholderRes,
                                        boolean clearPaddingOnImage) {
        if (localPath == null || localPath.trim().isEmpty()) {
            imageView.setImageResource(placeholderRes);
            return;
        }
        Bitmap bmp = MEMORY_CACHE.get(localPath);
        if (bmp == null || bmp.isRecycled()) {
            bmp = decodeLocalBitmap(localPath);
            if (bmp != null) MEMORY_CACHE.put(localPath, bmp);
        }
        if (bmp != null) {
            if (clearPaddingOnImage) imageView.setPadding(0, 0, 0, 0);
            imageView.setImageBitmap(bmp);
        } else {
            imageView.setImageResource(placeholderRes);
        }
    }

    /**
     * يستورد صور هوية المنشأة (الشعار، الختم، التوقيع) عند الدخول من جهاز آخر.
     */
    public static void restoreCompanyBrandImagesFromDoc(@NonNull Context context, @Nullable DocumentSnapshot compDoc) {
        if (compDoc == null || !compDoc.exists()) return;
        Context appCtx = context.getApplicationContext();
        PrefsManager prefs = PrefsManager.getInstance(appCtx);

        restoreSingleBrandImage(appCtx, prefs, compDoc.getString("logoHash"), MEDIA_COMPANY_LOGO, PrefsManager.KEY_LOGO_PATH, PrefsManager.KEY_LOGO_HASH);
        restoreSingleBrandImage(appCtx, prefs, compDoc.getString("stampHash"), MEDIA_COMPANY_STAMP, PrefsManager.KEY_STAMP_PATH, PrefsManager.KEY_STAMP_HASH);
        restoreSingleBrandImage(appCtx, prefs, compDoc.getString("signatureHash"), MEDIA_COMPANY_SIGNATURE, PrefsManager.KEY_SIGNATURE_PATH, PrefsManager.KEY_SIGNATURE_HASH);
    }

    private static void restoreSingleBrandImage(Context appCtx,
                                                PrefsManager prefs,
                                                @Nullable String remoteHash,
                                                @NonNull String mediaId,
                                                @NonNull String pathKey,
                                                @NonNull String hashKey) {
        if (remoteHash == null || remoteHash.trim().isEmpty()) return;
        downloadMediaAsync(appCtx, mediaId, remoteHash, (localPath, h) -> {
            if (localPath != null) {
                prefs.saveString(pathKey, localPath);
                prefs.saveString(hashKey, h != null ? h : remoteHash);
            }
        });
    }

    @Nullable
    public static File resolveReadableFile(@NonNull Context context,
                                           @Nullable String localPath,
                                           @Nullable String mediaId) {
        if (localPath != null && !localPath.trim().isEmpty()) {
            String trimmed = localPath.trim();
            if (trimmed.startsWith("file://")) {
                try {
                    Uri u = Uri.parse(trimmed);
                    if (u.getPath() != null) {
                        File f = new File(u.getPath());
                        if (f.exists() && f.length() > 0) return f;
                    }
                } catch (Exception ignored) {}
            } else if (!trimmed.startsWith("content://")) {
                File f = new File(trimmed);
                if (f.exists() && f.length() > 0) return f;
            }
        }
        if (mediaId != null && !mediaId.trim().isEmpty()) {
            File f = getLocalMediaFile(context, mediaId.trim());
            if (f.exists() && f.length() > 0) return f;
        }
        return null;
    }

    @Nullable
    private static Bitmap decodeLocalBitmap(@NonNull String path) {
        try {
            return BitmapFactory.decodeFile(path);
        } catch (Throwable t) {
            return null;
        }
    }

    @NonNull
    private static byte[] readAllBytes(@NonNull File file) {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = fis.read(buf)) != -1) {
                baos.write(buf, 0, r);
            }
            return baos.toByteArray();
        } catch (Throwable t) {
            return new byte[0];
        }
    }
}
