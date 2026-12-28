package com.hpp.accountantpro.utils;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.ViewGroup;
import android.widget.ImageView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import java.util.List;

final class ThermalPreview {
    static void show(Activity host, byte[] data, ThermalPage page, Runnable print, Runnable cancel) {
        if (host == null || host.isFinishing() || host.isDestroyed()) {
            cancel.run();
            return;
        }
        RecyclerView list = new RecyclerView(host);
        list.setBackgroundColor(Color.WHITE);
        list.setLayoutManager(new LinearLayoutManager(host));
        if (page!=null) page.preview(list);
        else if (!bindRaster(host,data,list)) { cancel.run(); return; }
        var sheet = new com.hpp.accountantpro.ui.base.ActionSheet(host)
                .title(R.string.thermal_proof)
                .setView(list)
                .setPositiveButton(R.string.print, (dialog, which) -> print.run())
                .setNegativeButton(R.string.cancel, (dialog, which) -> cancel.run());
        sheet.setOnCancelListener(dialog -> cancel.run());
        sheet.show();
    }

    private static boolean bindRaster(Activity host,byte[] data,RecyclerView list) {
        List<ThermalBands> bands;
        try {
            bands = ThermalBands.parse(data);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
        list.setAdapter(new RecyclerView.Adapter<Holder>() {
            @Override public int getItemCount() { return bands.size(); }

            @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
                ImageView image = new ImageView(host);
                image.setAdjustViewBounds(true);
                image.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                return new Holder(image);
            }

            @Override public void onBindViewHolder(Holder holder, int position) {
                ThermalBands band = bands.get(position);
                int width = band.stride * 8;
                int[] pixels = new int[width * band.rows];
                for (int i = 0; i < pixels.length; i++) {
                    pixels[i] = (data[band.offset + i / 8] & (128 >> (i % 8))) == 0 ? Color.WHITE : Color.BLACK;
                }
                ImageView image = (ImageView) holder.itemView;
                image.setPadding(0, band.gap, 0, 0);
                image.setImageBitmap(Bitmap.createBitmap(pixels, width, band.rows, Bitmap.Config.RGB_565));
            }
        });
        return true;
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        Holder(ImageView image) { super(image); }
    }
}
