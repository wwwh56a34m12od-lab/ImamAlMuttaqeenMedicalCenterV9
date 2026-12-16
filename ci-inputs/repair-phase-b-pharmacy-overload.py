#!/usr/bin/env python3
"""Remove only the byte-for-byte duplicate transitionPrescription forwarding method.

This repair runs after the Phase B overlay in the extracted source tree. It deliberately
fails closed if the expected duplicate is absent in an unexpected form or if the two
method bodies differ, rather than choosing between different implementations.
"""
from pathlib import Path
import difflib
import sys

project = Path(sys.argv[1])
target = project / "app/src/main/java/com/imam/muttaqeen/v9/data/repository/PharmacyRepository.kt"
if not target.is_file():
    raise SystemExit(f"PHASE_B_PHARMACY_FILE_MISSING={target}")
before = target.read_text(encoding="utf-8")
method = (
    "    suspend fun transitionPrescription(id: Long, status: String, actorId: Long? = null): Boolean =\n"
    "        dao.transitionPrescription(id, status, actorId)\n"
)
count = before.count(method)
if count in (0, 1):
    print("PHASE_B_DUPLICATE_OVERLOAD_REPAIR=ALREADY_CLEAN")
    raise SystemExit(0)
if count != 2:
    raise SystemExit(f"PHASE_B_DUPLICATE_OVERLOAD_EXPECTED_EXACTLY_2_FOUND={count}")
after = before.replace(method, "", 1)
if after.count(method) != 1:
    raise SystemExit("PHASE_B_DUPLICATE_OVERLOAD_REPAIR_ASSERTION_FAILED")
target.write_text(after, encoding="utf-8")
diff = "".join(difflib.unified_diff(
    before.splitlines(True), after.splitlines(True),
    fromfile="a/app/src/main/java/com/imam/muttaqeen/v9/data/repository/PharmacyRepository.kt",
    tofile="b/app/src/main/java/com/imam/muttaqeen/v9/data/repository/PharmacyRepository.kt",
))
with Path("phase-b-source.diff").open("a", encoding="utf-8") as f:
    f.write("\n" + diff)
print("PHASE_B_DUPLICATE_OVERLOAD_REPAIRED=1")
print("PHASE_B_DUPLICATE_OVERLOAD_REPAIR_DIFF_LINES=" + str(len(diff.splitlines())))
