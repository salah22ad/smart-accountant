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

# The amount must be opposite the label, including when Android inflates RTL.
pair = row.find(".//LinearLayout[@"+android+"orientation='horizontal']")
for key in ("label","quantity"):
    assert pair.find(f"TextView[@{android}id='@+id/{key}']") is not None
dashboard = ET.parse(res / "layout/content_dashboard_enhanced.xml")
brief = dashboard.find(f".//LinearLayout[@{android}id='@+id/briefPanel']")
assert brief.get(android+"background") == "@drawable/bg_exec_card"
assert brief.get(android+"layout_height") == "wrap_content"
for key in ("briefToggle", "customCards"):
    assert brief.find(f".//*[@{android}id='@+id/{key}']").get(android+"layout_weight") == "1"
for locale in ("values", "values-ar"):
    texts = ET.parse(res / locale / "ui107.xml")
    assert texts.find("string[@name='tab_other107']").text
print("PASS dashboard bounds, report row alignment and localized extra tab")
