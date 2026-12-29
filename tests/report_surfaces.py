"""Resource checks for the two modes used by the operational report and sheets."""
from pathlib import Path
from xml.etree import ElementTree as ET

res = Path(__file__).resolve().parents[1] / "app/src/main/res"
android = "{http://schemas.android.com/apk/res/android}"
style = ET.parse(res / "values/styles.xml").find("style[@name='Widget.AccountantPro.ExpressiveBottomSheet']")
attributes = {item.get("name"):item.text for item in style}
for key in ("android:background", "backgroundTint"):
    assert attributes[key] == "@color/surface_color", key

for variant in ("values", "values-night"):
    palette = {color.get("name"):color.text for file in (res / variant).glob("colors*.xml")
               for color in ET.parse(file).findall("color")}
    for name in ("surface_color", "exec_rep_bg", "exec_rep_header_bg", "exec_rep_surface"):
        value = palette[name]
        assert len(value) == 7 or value.upper().startswith("#FF"), (variant,name,value)

row = ET.parse(res / "layout/item_operational_report.xml")
for name in ("label", "details", "quantity"):
    view = row.find(f".//TextView[@{android}id='@+id/{name}']")
    assert view.get(android+"layout_height") == "wrap_content"
    assert view.get(android+"maxLines") is None
print("PASS opaque day/night resources and flexible report rows")
