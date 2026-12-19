#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""P1-1: normalize posting accounts to rank-four leaves.

Run from the project root by copying this file into:
    python3 - <<'PYEOF'
    ...contents of P1_1.py...
    PYEOF

This is a local source patcher. It never pushes and never deletes application data.
For any existing v6 install, clear development app data before first launch of v7:
the 6->7 migration deliberately refuses to run rather than silently rewriting
historic journal lines. New installs seed the rank-four chart.
"""
from __future__ import annotations

import os
import subprocess
import sys
import tempfile
from pathlib import Path

BASE_COMMIT = "69bce0979eff8b71b0089c405d4db93def036ef5"
DB = "app/src/main/java/com/hpp/accountantpro/data/AppDatabase.java"
ENGINE = "app/src/main/java/com/hpp/accountantpro/accounting/AccountingEngine.java"
EXPENSE = "app/src/main/java/com/hpp/accountantpro/ui/vouchers/QuickExpenseBottomSheet.java"
CONSTANTS = "app/src/main/java/com/hpp/accountantpro/utils/AccountConstants.java"
STR_EN = "app/src/main/res/values/strings.xml"
STR_AR = "app/src/main/res/values-ar/strings.xml"
HANDOVER = "PROJECT_HANDOVER_LOG_PHASE_2.md"
SCHEMA7 = "app/schemas/com.hpp.accountantpro.data.AppDatabase/7.json"
ALLOW = {DB, ENGINE, EXPENSE, CONSTANTS, STR_EN, STR_AR, HANDOVER, SCHEMA7}


def git(root: Path, *args: str, check: bool = True) -> subprocess.CompletedProcess[str]:
    p = subprocess.run(["git", *args], cwd=root, text=True,
                       stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=False)
    if check and p.returncode:
        raise RuntimeError(p.stderr.strip() or f"فشل git {' '.join(args)}")
    return p


def replace_once(text: str, old: str, new: str, label: str) -> str:
    n = text.count(old)
    if n != 1:
        raise RuntimeError(f"مرساة {label} ظهرت {n} مرة بدلاً من مرة واحدة؛ لا تغييرات كُتبت.")
    return text.replace(old, new, 1)


def atomic_write(path: Path, data: bytes) -> None:
    fd, tmp = tempfile.mkstemp(prefix=f".{path.name}.p1-1-", dir=str(path.parent))
    try:
        with os.fdopen(fd, "wb") as f:
            f.write(data)
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp, path)
    finally:
        if os.path.exists(tmp):
            os.unlink(tmp)


def patch_db(text: str) -> str:
    text = replace_once(text, "}, version = 6, exportSchema = true)",
                        "}, version = 7, exportSchema = true)", "Room version 6->7")
    text = replace_once(
        text,
        "            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)",
        "            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)",
        "register MIGRATION_6_7")
    migration_anchor = """    public static AppDatabase getDatabase(final Context context) {
"""
    migration = '''    /**
     * P1-1 development reset gate. No historical journal lines or chart rows are
     * rewritten here. Existing v6 development installs must be cleared explicitly
     * before upgrading; production migration requires separately approved reclass.
     */
    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            throw new IllegalStateException("P1-1 development reset: clear app data (or uninstall) before opening Room v7. This migration never deletes or rewrites ledger data.");
        }
    };

'''
    text = replace_once(text, migration_anchor, migration + migration_anchor, "insert guarded Room migration")
    text = replace_once(
        text,
        "                            seedInitialData(appContext);\n",
        "                            seedInitialData(appContext);\n                            ensureRank4HierarchyAndReconcile(INSTANCE);\n",
        "rank-four normalization after fresh seed")
    text = replace_once(
        text,
        "            try { ensureRank4HierarchyAndReconcile(INSTANCE); } catch (Exception ignored) {}\n",
        "",
        "remove onOpen hierarchy rewrite")
    old_codes = '''            String[] groupCodes = {
                com.hpp.accountantpro.utils.AccountConstants.CODE_CASH_BOXES,
                com.hpp.accountantpro.utils.AccountConstants.CODE_BANKS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_INVENTORY,
                "1201",
                com.hpp.accountantpro.utils.AccountConstants.CODE_VAT_OUTPUT,
                com.hpp.accountantpro.utils.AccountConstants.CODE_CAPITAL,
                com.hpp.accountantpro.utils.AccountConstants.CODE_OPENING_OFFSET,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SALES_REVENUE,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SERVICE_REVENUE
            };'''
    new_codes = '''            String[] groupCodes = {
                com.hpp.accountantpro.utils.AccountConstants.CODE_CASH_BOXES,
                com.hpp.accountantpro.utils.AccountConstants.CODE_BANKS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_INVENTORY,
                "1201",
                com.hpp.accountantpro.utils.AccountConstants.CODE_VAT_OUTPUT,
                com.hpp.accountantpro.utils.AccountConstants.CODE_CAPITAL,
                com.hpp.accountantpro.utils.AccountConstants.CODE_OPENING_OFFSET,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SALES_REVENUE,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SERVICE_REVENUE,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SALES_RETURNS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_SALES_DISCOUNT,
                com.hpp.accountantpro.utils.AccountConstants.CODE_CASH_SURPLUS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_COGS,
                com.hpp.accountantpro.utils.AccountConstants.CODE_INVENTORY_ADJUSTMENTS,
                "5201", "5202", "5203", "5204", "5205", "5206"
            };'''
    text = replace_once(text, old_codes, new_codes, "operational rank-four account code set")
    text = replace_once(
        text,
        "                if (parent.isLeaf) {\n                    parent.isLeaf = false;",
        "                if (parent.isLeaf) {\n                    if (accDao.countJournalLinesForAccountSync(parent.id) > 0) {\n                        throw new IllegalStateException(\"P1-1: account \" + code + \" has historical journal lines; no local reassignment is allowed.\");\n                    }\n                    parent.isLeaf = false;",
        "guard historic journal lines")
    text = replace_once(
        text,
        "                    accDao.reassignJournalAccountSync(parent.id, existingChild.id);\n",
        "                    // Keep historical journal_entry_lines.account_id immutable.\n",
        "preserve append-only journal lines")
    # Add missing operational accounts to a brand-new development seed.
    text = replace_once(
        text,
        "            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_capital), AccountConstants.CODE_CAPITAL, AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 3, true, equity.id));\n",
        "            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_capital), AccountConstants.CODE_CAPITAL, AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 3, true, equity.id));\n            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_opening_offset), AccountConstants.CODE_OPENING_OFFSET, AccountType.EQUITY.name(), AccountNature.CREDIT.name(), 3, true, equity.id));\n",
        "seed opening-offset account 3102")
    text = replace_once(
        text,
        "            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_returns), AccountConstants.CODE_SALES_RETURNS, AccountType.REVENUE.name(), AccountNature.DEBIT.name(), 3, true, revenue.id));\n            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_discount), AccountConstants.CODE_SALES_DISCOUNT, AccountType.REVENUE.name(), AccountNature.DEBIT.name(), 3, true, revenue.id));\n",
        "            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_returns), AccountConstants.CODE_SALES_RETURNS, AccountType.REVENUE.name(), AccountNature.DEBIT.name(), 3, true, revenue.id));\n            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_sales_discount), AccountConstants.CODE_SALES_DISCOUNT, AccountType.REVENUE.name(), AccountNature.DEBIT.name(), 3, true, revenue.id));\n            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_cash_surplus), AccountConstants.CODE_CASH_SURPLUS, AccountType.REVENUE.name(), AccountNature.CREDIT.name(), 3, true, revenue.id));\n",
        "seed cash-surplus account 4201")
    text = replace_once(
        text,
        "            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_utilities), \"5203\", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));\n",
        "            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_utilities), \"5203\", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));\n            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_transport), \"5204\", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));\n            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_maintenance), \"5205\", AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));\n            accountDao.insert(new Account(appContext.getString(R.string.seed_acc_cash_shortage), AccountConstants.CODE_CASH_SHORTAGE, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, true, adminExp.id));\n",
        "seed operational expenses 5204-5206")
    return text


def patch_engine(text: str) -> str:
    old = '''        Account existing = accountDao.getAccountByCodeSync(code);
        if (existing != null) return existing.id;

        Account parent = preferredParentCode != null ? accountDao.getAccountByCodeSync(preferredParentCode) : null;
        if (parent == null) {
            parent = accountDao.getAccountByCodeSync(fallbackRootCode);
        }
        String parentId = parent != null ? parent.id : null;
        int level = parent != null ? (parent.level + 1) : 2;

        Account created = new Account(name, code, accountType, accountNature, level, true, parentId);
        accountDao.insert(created);
        return created.id;'''
    new = '''        Account existing = accountDao.getAccountByCodeSync(code);
        if (existing != null && existing.isLeaf && existing.level == 4 && !existing.isDeleted) return existing.id;
        String leafCode = code;
        Account parent;
        if (existing != null) {
            Account child = accountDao.getAccountByCodeSync(code + "01");
            if (child != null && child.isLeaf && child.level == 4 && !child.isDeleted) return child.id;
            if (existing.isLeaf) {
                if (accountDao.countJournalLinesForAccountSync(existing.id) > 0) {
                    throw new IllegalStateException("Account " + code + " has ledger history; rank-four conversion requires a clean development database.");
                }
                existing.isLeaf = false;
                existing.updatedAt = System.currentTimeMillis();
                existing.isSynced = false;
                accountDao.update(existing);
            }
            parent = existing;
            leafCode = code + "01";
        } else {
            parent = preferredParentCode != null ? accountDao.getAccountByCodeSync(preferredParentCode) : null;
            if (parent == null) parent = accountDao.getAccountByCodeSync(fallbackRootCode);
            if (parent == null) throw new IllegalStateException("Missing parent for system account " + code);
            if (parent.level < 3) {
                String groupCode = code.length() > 4 ? code.substring(0, 4) : code;
                Account group = accountDao.getAccountByCodeSync(groupCode);
                if (group == null) {
                    group = new Account(name + " - Group", groupCode, accountType, accountNature, 3, false, parent.id);
                    accountDao.insert(group);
                } else if (group.isLeaf) {
                    if (accountDao.countJournalLinesForAccountSync(group.id) > 0) {
                        throw new IllegalStateException("Account " + groupCode + " has ledger history; rank-four conversion requires a clean development database.");
                    }
                    group.isLeaf = false;
                    group.updatedAt = System.currentTimeMillis();
                    group.isSynced = false;
                    accountDao.update(group);
                }
                parent = group;
                if (code.length() <= 4) leafCode = code + "01";
            }
        }
        Account leaf = accountDao.getAccountByCodeSync(leafCode);
        if (leaf != null) {
            if (leaf.isLeaf && leaf.level == 4 && !leaf.isDeleted) return leaf.id;
            throw new IllegalStateException("System posting code is not a rank-four leaf: " + leafCode);
        }
        Account created = new Account(name, leafCode, accountType, accountNature, 4, true, parent.id);
        accountDao.insert(created);
        return created.id;'''
    text = replace_once(text, old, new, "ensureSystemLeafAccountSync")
    old_resolve = '''        if (acc.isLeaf) return acc;
        if (acc.code != null && !acc.code.trim().isEmpty()) {
            Account child = accountDao.getAccountByCodeSync(acc.code.trim() + "01");
            if (child != null && !child.isDeleted && child.isActive && child.isLeaf) {
                return child;
            }
        }
        return acc;'''
    new_resolve = '''        if (acc.isLeaf && acc.level == 4) return acc;
        if (acc.code != null && !acc.code.trim().isEmpty()) {
            Account child = accountDao.getAccountByCodeSync(acc.code.trim() + "01");
            if (child != null && !child.isDeleted && child.isActive && child.isLeaf && child.level == 4) return child;
        }
        throw new IllegalStateException("No rank-four posting leaf exists for account " + acc.code);'''
    text = replace_once(text, old_resolve, new_resolve, "resolvePostingAccountSync rank-four enforcement")
    return text


def patch_expense(text: str) -> str:
    old = '''        AccountDao dao = db.accountDao();
        Account existing = dao.getAccountByCodeSync(code);
        if (existing != null) {
            if (!existing.isLeaf) {
                throw new IllegalStateException("Expense account code " + code + " is a group account");
            }
            return existing.id;
        }

        Account parent = dao.getAccountByCodeSync("52");
        if (parent == null) {
            parent = dao.getAccountByCodeSync(AccountConstants.CODE_EXPENSES);
        }
        Account created = new Account(
                name,
                code,
                AccountType.EXPENSE.name(),
                AccountNature.DEBIT.name(),
                parent != null ? parent.level + 1 : 3,
                true,
                parent != null ? parent.id : null
        );
        dao.insert(created);
        return created.id;'''
    new = '''        AccountDao dao = db.accountDao();
        Account existing = dao.getAccountByCodeSync(code);
        if (existing != null && existing.isLeaf && existing.level == 4 && !existing.isDeleted) return existing.id;
        String leafCode = code.length() > 4 ? code : code + "01";
        Account category = existing;
        if (category != null && category.isLeaf) {
            if (dao.countJournalLinesForAccountSync(category.id) > 0) {
                throw new IllegalStateException("Expense account " + code + " has ledger history; rank-four conversion requires a clean development database.");
            }
            category.isLeaf = false;
            category.updatedAt = System.currentTimeMillis();
            category.isSynced = false;
            dao.update(category);
        }
        if (category == null) {
            Account parent = dao.getAccountByCodeSync("52");
            if (parent == null) parent = dao.getAccountByCodeSync(AccountConstants.CODE_EXPENSES);
            if (parent == null) throw new IllegalStateException("Missing expense parent account 52/5");
            category = new Account(name, code, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, false, parent.id);
            dao.insert(category);
        }
        if (!category.isLeaf && category.level < 3) {
            throw new IllegalStateException("Expense category must be a level-three group: " + code);
        }
        Account leaf = dao.getAccountByCodeSync(leafCode);
        if (leaf != null) {
            if (leaf.isLeaf && leaf.level == 4 && !leaf.isDeleted) return leaf.id;
            throw new IllegalStateException("Expense posting account is not a rank-four leaf: " + leafCode);
        }
        Account created = new Account(name, leafCode, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 4, true, category.id);
        dao.insert(created);
        return created.id;'''
    return replace_once(text, old, new, "ensureExpenseAccountSync")


def patch_constants(text: str) -> str:
    old = '''            CODE_EXPENSES, CODE_COGS, CODE_INVENTORY_ADJUSTMENTS, "52", "5201", "5202", "5203", CODE_CASH_SHORTAGE
    ));'''
    new = '''            CODE_EXPENSES, CODE_COGS, CODE_INVENTORY_ADJUSTMENTS, "52", "5201", "5202", "5203", "5204", "5205", CODE_CASH_SHORTAGE,
            "310101", "310201", "410101", "410201", "410301", "410401", "420101", "510101", "510201",
            "520101", "520201", "520301", "520401", "520501", "520601"
    ));'''
    return replace_once(text, old, new, "system-account child-code allowlist")


def patch_strings(text: str, resources: dict[str, str], label: str) -> str:
    for name in resources:
        if f'name="{name}"' in text:
            raise RuntimeError(f"مورد {name} موجود مسبقاً في {label}; راجع النص يدوياً.")
    pos = text.rfind("</resources>")
    if pos < 0:
        raise RuntimeError(f"تعذر العثور على </resources> في {label}.")
    additions = "".join(f'    <string name="{k}">{v}</string>\n' for k, v in resources.items())
    return text[:pos] + additions + text[pos:]


def main() -> None:
    root = Path.cwd().resolve()
    top = Path(git(root, "rev-parse", "--show-toplevel").stdout.strip()).resolve()
    if top != root:
        raise RuntimeError("يجب تشغيل السكريبت من جذر مستودع Git.")
    if git(root, "merge-base", "--is-ancestor", BASE_COMMIT, "HEAD", check=False).returncode:
        raise RuntimeError(f"الـcommit {BASE_COMMIT[:7]} ليس ancestor للـHEAD الحالي.")
    status = git(root, "status", "--porcelain=v1", "--untracked-files=all").stdout
    if status.strip():
        raise RuntimeError("يجب أن يكون الفهرس وشجرة العمل نظيفين قبل التشغيل:\n" + status)
    missing = [p for p in [DB, ENGINE, EXPENSE, CONSTANTS, STR_EN, STR_AR, HANDOVER] if not (root / p).is_file()]
    if missing:
        raise RuntimeError("ملفات مطلوبة غير موجودة: " + ", ".join(missing))
    if (root / SCHEMA7).exists():
        raise RuntimeError(f"{SCHEMA7} موجود مسبقاً رغم نظافة Git؛ راجع Room schema قبل الاستبدال.")

    paths = {"db": DB, "engine": ENGINE, "expense": EXPENSE, "constants": CONSTANTS,
             "en": STR_EN, "ar": STR_AR, "handover": HANDOVER}
    original = {k: (root / rel).read_bytes() for k, rel in paths.items()}
    original_by_path = {rel: original[k] for k, rel in paths.items()}
    texts = {k: original[k].decode("utf-8") for k in paths}
    # Build every transformed file in memory before writing any file.
    texts["db"] = patch_db(texts["db"])
    texts["engine"] = patch_engine(texts["engine"])
    texts["expense"] = patch_expense(texts["expense"])
    texts["constants"] = patch_constants(texts["constants"])
    en = {"seed_acc_opening_offset": "Opening balance offset", "seed_acc_cash_surplus": "Cash surplus",
          "seed_acc_transport": "Transportation expense", "seed_acc_maintenance": "Maintenance expense",
          "seed_acc_cash_shortage": "Cash shortage"}
    ar = {"seed_acc_opening_offset": "أرصدة افتتاحية وتسوية رأس المال", "seed_acc_cash_surplus": "زيادة الصندوق",
          "seed_acc_transport": "مصروفات النقل", "seed_acc_maintenance": "مصروفات الصيانة",
          "seed_acc_cash_shortage": "عجز الصندوق"}
    texts["en"] = patch_strings(texts["en"], en, "values/strings.xml")
    texts["ar"] = patch_strings(texts["ar"], ar, "values-ar/strings.xml")
    handover_note = '''\n\n#### P1-1 — تهيئة أوراق المستوى الرابع\n- زُرعت الحسابات التشغيلية الناقصة (3102 و4201 و5204-5206) وأُنشئت لها أوراق posting من الرتبة الرابعة `is_leaf=1` بعد تهيئة الشجرة؛ عُدّل إنشاء الحسابات النظامية والمصروفات لمنع إنشاء أوراق رتبة ثالثة.\n- نُقل تشغيل تهيئة الشجرة الجديدة إلى مسار إنشاء قاعدة البيانات، وأزيلت المصالحة غير المتزامنة من `onOpen`. لا يعيد الإصلاح كتابة `journal_entry_lines.account_id`، ويرفض تهيئة مجموعة مرتبطة بقيود تاريخية.\n- أُضيف Room v6→v7 migration gate: لا يمسح بيانات ولا يغيّر دفتر الأستاذ؛ يرفض ترقية أي قاعدة v6، ويجب مسح بيانات التطبيق التطويرية قبل أول تشغيل للإصدار الجديد. لا تمثل هذه السياسة ترقية إنتاجية.\n- `SapAccountGuard` بقي يقصر "الحساب العام" على `level == 4 && isLeaf` ويستبعد حسابات الرقابة.\n- مخططات Room 4/5/6 غير موجودة في خط الأساس (المتوفر 3.json فقط)؛ لن تُنشأ نسخ مخترعة. يتوقع توليد 7.json من Room annotation processor عند نجاح البناء.\n- الترقيم الفريد لأرقام المستندات عبر الموظفين مطلب مستقل؛ هذا السكريبت لا يغيّر `invoiceNumber` أو `voucherNumber` أو أرقام المنتجات.\n'''
    if "#### P1-1 — تهيئة أوراق المستوى الرابع" in texts["handover"]:
        raise RuntimeError("سجل P1-1 موجود مسبقاً؛ لن يُكرر الإدخال.")
    texts["handover"] += handover_note

    changed = []
    created_schema = root / SCHEMA7
    try:
        for key, rel in paths.items():
            target = root / rel
            data = texts[key].encode("utf-8")
            if data != original[key]:
                atomic_write(target, data)
                changed.append(rel)
        # Mechanical postconditions before build.
        dbtext = (root / DB).read_text(encoding="utf-8")
        engtext = (root / ENGINE).read_text(encoding="utf-8")
        exptext = (root / EXPENSE).read_text(encoding="utf-8")
        guard = (root / "app/src/main/java/com/hpp/accountantpro/utils/SapAccountGuard.java").read_text(encoding="utf-8")
        assert "version = 7, exportSchema = true" in dbtext
        assert "MIGRATION_6_7" in dbtext and "clear development app data" in dbtext
        assert "reassignJournalAccountSync(parent.id, existingChild.id)" not in dbtext
        assert "ensureRank4HierarchyAndReconcile(INSTANCE);" in dbtext
        assert "if (acc.isLeaf && acc.level == 4) return acc;" in engtext
        assert "created = new Account(name, leafCode, accountType, accountNature, 4, true, parent.id)" in engtext
        assert "Expense posting account is not a rank-four leaf" in exptext
        assert "if (a.level != 4 || !a.isLeaf) continue;" in guard
        diff = git(root, "diff", "--check")
        if diff.returncode:
            raise RuntimeError("فشل git diff --check:\n" + diff.stdout + diff.stderr)
        # Run local unit tests and compilation; no commit is created if SDK/tests are unavailable.
        gradle = ["bash", "./gradlew"] if not os.access(root / "gradlew", os.X_OK) else ["./gradlew"]
        subprocess.run(gradle + [":app:compileDebugJavaWithJavac", ":app:testDebugUnitTest", "--no-daemon"], cwd=root, check=True)
        if not created_schema.is_file():
            raise RuntimeError("نجح Gradle لكن schema 7.json لم يتولد؛ لن أنشئ commit.")
        # Schema generation is expected and is the only allowed new untracked file.
        diffnames = set(git(root, "diff", "--name-only").stdout.splitlines())
        if diffnames - ALLOW:
            raise RuntimeError("تغييرات خارج allowlist: " + ", ".join(sorted(diffnames - ALLOW)))
        status_after = git(root, "status", "--porcelain=v1", "--untracked-files=all").stdout.splitlines()
        status_paths = {line[3:] for line in status_after if len(line) >= 4}
        if status_paths - ALLOW:
            raise RuntimeError("ملفات untracked/معدّلة خارج allowlist: " + ", ".join(sorted(status_paths - ALLOW)))
        # Stage an explicit allowlist only.
        staged_paths = set(changed) | {SCHEMA7}
        if not staged_paths <= ALLOW:
            raise RuntimeError("تم تجاوز allowlist قبل staging.")
        subprocess.run(["git", "add", "--", *sorted(staged_paths)], cwd=root, check=True)
        staged = set(git(root, "diff", "--cached", "--name-only").stdout.splitlines())
        if staged != staged_paths:
            raise RuntimeError(f"الملفات staged غير مطابقة: {sorted(staged)}")
        subprocess.run(["git", "commit", "-m", "fix(accounting): normalize rank-four account hierarchy (P1-1)"], cwd=root, check=True)
        print("اكتمل P1-1 وأنشئ commit محلي بعد نجاح compile/unit tests. لم يُنفّذ push.")
        print("تنبيه: امسح بيانات التطبيق التطويرية قبل أول تشغيل للإصدار الجديد؛ migration 6->7 يرفض فتح أي قاعدة v6 ولا يحذفها.")
        print("ترقيم UUID لأرقام المستندات لم يتغير؛ سيُعالج كطلب منفصل.")
    except Exception:
        # Restore every pre-existing file touched by this runner; remove only the new generated schema.
        for rel in reversed(changed):
            atomic_write(root / rel, original_by_path[rel])
        if created_schema.exists() and not (root / SCHEMA7).is_symlink():
            created_schema.unlink()
        subprocess.run(["git", "reset", "--quiet"], cwd=root, check=False)
        raise


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"P1-1: توقف آمن، لم يُنشأ commit: {exc}", file=sys.stderr)
        sys.exit(2)
