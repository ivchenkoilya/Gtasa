"""Run from the root, no additional dependencies."""
import hashlib
from pathlib import Path
import re
import xml.etree.ElementTree as ET
main = Path("app/src/main")

def resources(suffix):
    tree = ET.parse(main / f"res/values{suffix}/strings.xml")
    values = {row.attrib["name"]: row.text for row in tree.getroot()}
    assert len(values) == len(tree.getroot())
    return values

en, ru = resources(""), resources("-ru")
assert en.keys() == ru.keys()
for key, value in en.items():
    assert value and ru[key]
    assert re.findall(r"%[0-9]+\$[ds]", value) == re.findall(r"%[0-9]+\$[ds]", ru[key])
source = "\n".join(p.read_text() for p in (main / "java").rglob("*.kt"))
unknown = set(re.findall(r"R\.string\.(\w+)", source)) - set(en) - {"app_name"}
assert not unknown, unknown
for path in (main / "assets").glob("*.webp"):
    data = path.read_bytes()
    assert data[:4] == b"RIFF" and data[8:12] == b"WEBP"
    assert int.from_bytes(data[4:8], "little") + 8 == len(data), path
    print(path, hashlib.sha256(data).hexdigest())
assert len(list((main / "assets").glob("*.webp"))) == 3
manifest = ET.parse(main / "AndroidManifest.xml")
requested={p.attrib["{http://schemas.android.com/apk/res/android}name"] for p in manifest.findall("uses-permission")}
assert requested=={"android.permission."+p for p in ("INTERNET","CAMERA","READ_CONTACTS","ACCESS_COARSE_LOCATION","WRITE_SETTINGS")}
for name in ("tap_fx","select_fx","back_fx","plug_fx","unplug_fx","westbound"):
    assert (main / "res/raw" / (name+".ogg")).read_bytes().startswith(b"OggS")
print(len(en), "localized strings in each language, resource references OK")
