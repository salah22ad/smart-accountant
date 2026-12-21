'use strict';

const { onCall, HttpsError } = require('firebase-functions/v2/https');
const { defineSecret } = require('firebase-functions/params');
const logger = require('firebase-functions/logger');
const admin = require('firebase-admin');
const nodemailer = require('nodemailer');
const crypto = require('node:crypto');

admin.initializeApp();
const db = admin.firestore();

const SMTP_HOST = defineSecret('EMPLOYEE_SMTP_HOST');
const SMTP_PORT = defineSecret('EMPLOYEE_SMTP_PORT');
const SMTP_USER = defineSecret('EMPLOYEE_SMTP_USER');
const SMTP_PASS = defineSecret('EMPLOYEE_SMTP_PASS');
const SMTP_FROM = defineSecret('EMPLOYEE_SMTP_FROM');
const OTP_HMAC_KEY = defineSecret('EMPLOYEE_OTP_HMAC_KEY');

const CODE_TTL_MS = 10 * 60 * 1000;
const MAX_VERIFY_ATTEMPTS = 5;
const MAX_REQUESTS_PER_WINDOW = 4;
const REQUEST_WINDOW_MS = 15 * 60 * 1000;

function normalizeEmail(value) {
  return String(value || '').trim().toLowerCase();
}

function normalizePhone(value) {
  return String(value || '').replace(/[٠-٩۰-۹]/g, (d) => {
    const cp = d.codePointAt(0);
    return String(cp >= 0x06f0 ? cp - 0x06f0 : cp - 0x0660);
  }).replace(/\D/g, '').replace(/^00/, '');
}

function lookupKey(identifier) {
  const raw = String(identifier || '').trim();
  const normalized = raw.includes('@') ? normalizeEmail(raw) : normalizePhone(raw);
  if (!normalized || normalized.length < 7) {
    throw new HttpsError('invalid-argument', 'بيانات الدخول غير صالحة.');
  }
  const prefix = raw.includes('@') ? 'em_' : 'ph_';
  return prefix + crypto.createHash('sha256').update(normalized, 'utf8').digest('hex');
}

function codeDigest(challengeId, code) {
  return crypto.createHmac('sha256', OTP_HMAC_KEY.value())
      .update(`${challengeId}:${String(code).trim()}`, 'utf8').digest('hex');
}

function safeEqualHex(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || a.length !== b.length) return false;
  return crypto.timingSafeEqual(Buffer.from(a, 'hex'), Buffer.from(b, 'hex'));
}

function companyLabel(data, companyId) {
  const candidates = [data.name, data.companyName, data.shopName, data.shop_name_ar, data.nameAr];
  for (const value of candidates) {
    if (typeof value === 'string' && value.trim()) return value.trim();
  }
  return `منشأة ${companyId}`;
}

function mailTransport() {
  const port = Number(SMTP_PORT.value() || 587);
  return nodemailer.createTransport({
    host: SMTP_HOST.value(),
    port,
    secure: port === 465,
    auth: { user: SMTP_USER.value(), pass: SMTP_PASS.value() },
    tls: { minVersion: 'TLSv1.2' },
  });
}

async function throttleRequest(ip, identityHash) {
  const now = Date.now();
  const refs = [
    db.collection('employee_auth_rate_limits').doc(`ip_${ip || 'unknown'}`),
    db.collection('employee_auth_rate_limits').doc(`id_${identityHash}`),
  ];
  await db.runTransaction(async (tx) => {
    const snaps = await Promise.all(refs.map((ref) => tx.get(ref)));
    for (const snap of snaps) {
      const d = snap.exists ? snap.data() : {};
      const since = Number(d.windowStartMs || 0);
      const count = since > now - REQUEST_WINDOW_MS ? Number(d.count || 0) : 0;
      if (count >= MAX_REQUESTS_PER_WINDOW) {
        throw new HttpsError('resource-exhausted', 'تجاوزت عدد محاولات إرسال الرمز. حاول لاحقًا.');
      }
    }
    for (let i = 0; i < refs.length; i++) {
      const d = snaps[i].exists ? snaps[i].data() : {};
      const since = Number(d.windowStartMs || 0);
      const active = since > now - REQUEST_WINDOW_MS;
      tx.set(refs[i], {
        windowStartMs: active ? since : now,
        count: active ? Number(d.count || 0) + 1 : 1,
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
  });
}

exports.requestEmployeeLoginCode = onCall({
  region: 'us-central1',
  secrets: [SMTP_HOST, SMTP_PORT, SMTP_USER, SMTP_PASS, SMTP_FROM, OTP_HMAC_KEY],
  enforceAppCheck: false,
  maxInstances: 10,
}, async (request) => {
  const key = lookupKey(request.data && request.data.identifier);
  const identityHash = crypto.createHash('sha256').update(key).digest('hex');
  await throttleRequest(request.rawRequest && request.rawRequest.ip, identityHash);

  const indexSnap = await db.collection('employee_login_index').doc(key).get();
  if (!indexSnap.exists) throw new HttpsError('not-found', 'تعذر التحقق من الموظف أو بريده المسجل.');
  const index = indexSnap.data();
  const companyId = String(index.companyId || '').trim();
  const memberId = String(index.memberId || '').trim();
  if (!companyId || !memberId || index.isActive === false) {
    throw new HttpsError('permission-denied', 'حساب الموظف غير نشط أو غير مكتمل.');
  }

  const memberRef = db.doc(`companies/${companyId}/members/${memberId}`);
  const [memberSnap, companySnap] = await Promise.all([
    memberRef.get(), db.doc(`companies/${companyId}`).get(),
  ]);
  if (!memberSnap.exists || !companySnap.exists) {
    throw new HttpsError('not-found', 'تعذر التحقق من الموظف أو منشأته.');
  }
  const member = memberSnap.data();
  if (member.isActive === false || memberId !== String(member.memberId || member.uid || memberId)) {
    throw new HttpsError('permission-denied', 'حساب الموظف غير نشط.');
  }
  const email = normalizeEmail(member.email);
  if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    throw new HttpsError('failed-precondition', 'يجب أن يكون للموظف بريد إلكتروني صحيح مسجل لدى مالك المنشأة.');
  }

  const code = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
  const challengeId = crypto.randomUUID();
  const expiresAtMs = Date.now() + CODE_TTL_MS;
  const companyName = companyLabel(companySnap.data(), companyId);
  const employeeName = String(member.name || member.fullName || 'موظفنا').trim();
  const challengeRef = db.collection('employee_login_challenges').doc(challengeId);

  await challengeRef.set({
    companyId,
    memberId,
    email,
    codeDigest: codeDigest(challengeId, code),
    expiresAtMs,
    attempts: 0,
    used: false,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  try {
    await mailTransport().sendMail({
      from: { address: SMTP_FROM.value(), name: companyName },
      to: email,
      subject: `${companyName} — رمز الدخول`,
      text: `مرحبًا ${employeeName}،\n\nأهلًا بك في ${companyName}. رمز التحقق لإكمال تسجيل الدخول هو: ${code}\n\nتنتهي صلاحية الرمز خلال 10 دقائق، ويُستخدم مرة واحدة. لا تشاركه مع أي شخص. إذا لم تطلب الدخول فتجاهل هذه الرسالة.`,
      html: `<div dir="rtl" style="font-family:Arial,sans-serif;line-height:1.8"><h2>${escapeHtml(companyName)}</h2><p>مرحبًا ${escapeHtml(employeeName)}، أهلًا بك في فريق العمل.</p><p>رمز التحقق لإكمال تسجيل الدخول:</p><div style="font-size:30px;font-weight:bold;letter-spacing:8px">${code}</div><p>تنتهي صلاحية الرمز خلال 10 دقائق ويُستخدم مرة واحدة. لا تشاركه مع أي شخص.</p><p>إذا لم تطلب الدخول فتجاهل هذه الرسالة.</p></div>`,
    });
  } catch (error) {
    await challengeRef.delete().catch(() => {});
    logger.error('Employee login email delivery failed', { companyId, memberId, error: String(error) });
    throw new HttpsError('unavailable', 'تعذر إرسال رمز التحقق. حاول لاحقًا.');
  }

  return { challengeId, maskedEmail: maskEmail(email), expiresInSeconds: CODE_TTL_MS / 1000 };
});

exports.verifyEmployeeLoginCode = onCall({
  region: 'us-central1',
  secrets: [OTP_HMAC_KEY],
  enforceAppCheck: false,
  maxInstances: 10,
}, async (request) => {
  const challengeId = String((request.data && request.data.challengeId) || '').trim();
  const code = String((request.data && request.data.code) || '').trim();
  if (!/^[0-9a-f-]{36}$/i.test(challengeId) || !/^\d{6}$/.test(code)) {
    throw new HttpsError('invalid-argument', 'رمز التحقق غير صالح.');
  }

  const ref = db.collection('employee_login_challenges').doc(challengeId);
  const result = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) throw new HttpsError('not-found', 'انتهت صلاحية طلب الدخول. اطلب رمزًا جديدًا.');
    const d = snap.data();
    if (d.used || Number(d.expiresAtMs) < Date.now()) {
      tx.delete(ref);
      throw new HttpsError('deadline-exceeded', 'انتهت صلاحية الرمز. اطلب رمزًا جديدًا.');
    }
    if (Number(d.attempts || 0) >= MAX_VERIFY_ATTEMPTS) {
      tx.delete(ref);
      throw new HttpsError('resource-exhausted', 'تجاوزت عدد محاولات الرمز. اطلب رمزًا جديدًا.');
    }
    const matches = safeEqualHex(codeDigest(challengeId, code), d.codeDigest);
    if (!matches) {
      tx.update(ref, { attempts: Number(d.attempts || 0) + 1 });
      return { ok: false };
    }
    tx.delete(ref);
    return { ok: true, companyId: d.companyId, memberId: d.memberId };
  });
  if (!result.ok) throw new HttpsError('permission-denied', 'رمز التحقق غير صحيح.');

  const memberRef = db.doc(`companies/${result.companyId}/members/${result.memberId}`);
  const memberSnap = await memberRef.get();
  if (!memberSnap.exists || memberSnap.get('isActive') === false) {
    throw new HttpsError('permission-denied', 'حساب الموظف غير نشط.');
  }
  const role = String(memberSnap.get('role') || 'cashier');
  const customToken = await admin.auth().createCustomToken(result.memberId, {
    companyId: result.companyId,
    role,
    actorType: 'employee',
  });
  return { customToken, companyId: result.companyId, memberId: result.memberId };
});

function maskEmail(email) {
  const [name, domain] = email.split('@');
  const shown = name.length <= 2 ? `${name[0] || '*'}*` : `${name.slice(0, 2)}${'*'.repeat(Math.min(6, name.length - 2))}`;
  return `${shown}@${domain}`;
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, (ch) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  })[ch]);
}
