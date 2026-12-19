import re
from pathlib import Path

def patch_app_database():
    path = Path("app/src/main/java/com/hpp/accountantpro/data/AppDatabase.java")
    src = path.read_text(encoding="utf-8")

    # 1) Remove non-existent isGroup assignments & clean javadoc comment
    src_new = re.sub(r"[ \t]*parent\.isGroup\s*=\s*true;\s*\n", "", src)
    src_new = re.sub(r"[ \t]*child\.isGroup\s*=\s*false;\s*\n", "", src_new)
    src_new = src_new.replace("isGroup = false, isLeaf = true", "isLeaf = true")

    # 2) Only update parent when it actually flips from leaf -> group
    pat_parent = re.compile(
        r"([ \t]*)parent\.isLeaf\s*=\s*false;\s*\n[ \t]*accDao\.update\(parent\);"
    )
    if pat_parent.search(src_new):
        src_new = pat_parent.sub(
            lambda m: (
                f"{m.group(1)}if (parent.isLeaf) {{\n"
                f"{m.group(1)}    parent.isLeaf = false;\n"
                f"{m.group(1)}    parent.updatedAt = System.currentTimeMillis();\n"
                f"{m.group(1)}    parent.isSynced = false;\n"
                f"{m.group(1)}    accDao.update(parent);\n"
                f"{m.group(1)}}}"
            ),
            src_new,
            count=1,
        )
    elif "if (parent.isLeaf)" not in src_new:
        raise RuntimeError("Could not match parent.isLeaf/accDao.update(parent) in AppDatabase.java")

    # 3) Also reassign Box.accountId when moving 1101/1102 historical journals to rank-4 child
    if "db.boxDao().getAllBoxesSync()" not in src_new or "b.accountId = existingChild.id;" not in src_new:
        pat_reassign = re.compile(
            r"([ \t]*)(accDao\.reassignJournalAccountSync\(\s*parent\.id\s*,\s*existingChild\.id\s*\)\s*;)"
        )
        m = pat_reassign.search(src_new)
        if not m:
            raise RuntimeError("Could not match reassignJournalAccountSync call in AppDatabase.java")
        ind = m.group(1)
        box_block = (
            f"{ind}{m.group(2)}\n"
            f"{ind}if (com.hpp.accountantpro.utils.AccountConstants.CODE_CASH_BOXES.equals(code)\n"
            f"{ind}        || com.hpp.accountantpro.utils.AccountConstants.CODE_BANKS.equals(code)) {{\n"
            f"{ind}    java.util.List<Box> allBoxes = db.boxDao().getAllBoxesSync();\n"
            f"{ind}    if (allBoxes != null) {{\n"
            f"{ind}        long nowTs = System.currentTimeMillis();\n"
            f"{ind}        for (Box b : allBoxes) {{\n"
            f"{ind}            if (b != null && parent.id.equals(b.accountId)) {{\n"
            f"{ind}                b.accountId = existingChild.id;\n"
            f"{ind}                b.updatedAt = nowTs;\n"
            f"{ind}                b.isSynced = false;\n"
            f"{ind}                db.boxDao().update(b);\n"
            f"{ind}            }}\n"
            f"{ind}        }}\n"
            f"{ind}    }}\n"
            f"{ind}}}"
        )
        src_new = src_new[:m.start()] + box_block + src_new[m.end():]

    assert "isGroup" not in src_new, "isGroup still present in AppDatabase.java!"
    path.write_text(src_new, encoding="utf-8")
    print("OK: AppDatabase.java patched (no isGroup, guarded parent update, Box.accountId migration).")


def patch_accounting_engine():
    path = Path("app/src/main/java/com/hpp/accountantpro/accounting/AccountingEngine.java")
    src = path.read_text(encoding="utf-8")
    if "resolvePostingAccountSync(" in src:
        print("SKIP: resolvePostingAccountSync already present in AccountingEngine.java")
        return

    helper = (
        "    private Account resolvePostingAccountSync(@NonNull Account acc) {\n"
        "        if (acc.isLeaf) return acc;\n"
        "        if (acc.code != null && !acc.code.trim().isEmpty()) {\n"
        "            Account child = accountDao.getAccountByCodeSync(acc.code.trim() + \"01\");\n"
        "            if (child != null && !child.isDeleted && child.isActive && child.isLeaf) {\n"
        "                return child;\n"
        "            }\n"
        "        }\n"
        "        return acc;\n"
        "    }\n\n"
    )

    m_req = re.search(
        r"([ \t]*private\s+String\s+requireSystemAccountId\s*\(\s*@NonNull\s+String\s+code\s*\)\s*\{[^}]*?if\s*\(acc\s*==\s*null\)\s*\{[^}]*?\}\s*)return\s+acc\.id\s*;",
        src,
        re.DOTALL,
    )
    if not m_req:
        print("WARN: requireSystemAccountId did not match expected pattern; patch manually.")
        return

    src_new = (
        src[:m_req.start()]
        + helper
        + m_req.group(1)
        + "return resolvePostingAccountSync(acc).id;"
        + src[m_req.end():]
    )

    m_opt = re.search(
        r"(private\s+String\s+getOptionalAccountId\s*\(\s*@NonNull\s+String\s+code,\s*@NonNull\s+String\s+fallbackAccountId\s*\)\s*\{\s*Account\s+acc\s*=\s*accountDao\.getAccountByCodeSync\(code\);\s*)return\s+acc\s*!=\s*null\s*\?\s*acc\.id\s*:\s*fallbackAccountId\s*;",
        src_new,
        re.DOTALL,
    )
    if not m_opt:
        print("WARN: getOptionalAccountId did not match expected pattern; patch manually.")
    else:
        src_new = (
            src_new[:m_opt.start()]
            + m_opt.group(1)
            + "return acc != null ? resolvePostingAccountSync(acc).id : fallbackAccountId;"
            + src_new[m_opt.end():]
        )

    path.write_text(src_new, encoding="utf-8")
    print("OK: AccountingEngine.java patched (requireSystemAccountId/getOptionalAccountId -> rank-4 leaf).")
    print("NOTE: Still inspect lines 1070-1120 (recordOpeningStockSync & postAccountOpeningBalanceSync) so 1104/3101 resolve to leaf too.")


def patch_en_warning_string():
    path = Path("app/src/main/res/values/strings.xml")
    src = path.read_text(encoding="utf-8")
    pat = re.compile(r'(<string\s+name="warning_accountant_only">).*?(</string>)', re.DOTALL)
    en_text = (
        "Warning: This section is for accountants; consult a financial accountant "
        "before adding accounts to ensure accurate accounts and reports."
    )
    if not pat.search(src):
        print("WARN: warning_accountant_only not found in values/strings.xml")
        return
    src_new = pat.sub(rf"\g<1>{en_text}\g<2>", src, count=1)
    path.write_text(src_new, encoding="utf-8")
    print("OK: values/strings.xml warning_accountant_only translated to English.")


if __name__ == "__main__":
    patch_app_database()
    patch_accounting_engine()
    patch_en_warning_string()
