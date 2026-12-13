"""Read-only contract check against dexdump -d output from the pinned native APKs.
Usage: python check_native_contract.py climate.dis
"""
import re
import sys
from pathlib import Path

texts = [Path(p).read_text(errors="replace") for p in sys.argv[1:]]
assert len(texts) == 1
checks = 0


def cls(descriptor):
    for text in texts:
        match = re.search(r"Class descriptor\s+: '" + re.escape(descriptor) + "'", text)
        if match:
            a = text.rfind("Class #", 0, match.start())
            b = text.find("Class #", match.end())
            return text[a:b if b >= 0 else None]
    raise AssertionError("Missing native class: " + descriptor)


def require(descriptor, name, signature):
    global checks
    pattern = r"name\s+: '" + re.escape(name) + r"'\n\s+type\s+: '" + re.escape(signature) + "'"
    assert re.search(pattern, cls(descriptor)), (descriptor, name, signature)
    checks += 1


climate = "Lcom/wt/airconditioner/"
for binding, owner in [("ContainerSeatVentHeatBinding", "SeatVentHeatContainer"), ("PageFrontAirBinding", "FrontAirContainer")]:
    name = climate + "databinding/" + binding + ";"
    require(name, "inflate", "(Landroid/view/LayoutInflater;)" + name)
    require(name, "getRoot", "()" + climate + "window/view/" + owner + ";")
for name in ["btnMainSeatHeat", "btnMainSeatVent", "btnCopilotSeatHeat", "btnCopilotSeatVent"]:
    require(climate + "databinding/ContainerSeatVentHeatBinding;", name, "Lcom/airbnb/lottie/LottieAnimationView;")
for name in ["animMainHeat", "animMainVent", "animCopilotHeat", "animCopilotVent"]:
    require(climate + "databinding/ContainerSeatVentHeatBinding;", name, "Landroidx/appcompat/widget/AppCompatImageView;")
for name in ["lavRecycleMode", "lavRearDefrost"]:
    require(climate + "databinding/PageFrontAirBinding;", name, climate + "window/view/custom/ScaleLottieAnimationView;")
require(climate + "config/CarConfigUtils;", "removeOnCarConfigChangedListener", "(" + climate + "config/CarConfigUtils$OnCarConfigChangedListener;)V")
assert "Superclass        : 'Landroid/widget/FrameLayout;'" in cls(climate + "window/view/panel/BaseView;")
require("Lcom/openos/skin/WTSkinManager;", "h", "Ljava/util/ArrayList;")
require("Lcom/openos/skin/WTSkinManager;", "g", "()Lcom/openos/skin/WTSkinManager;")
for method in ["detachView", "onDestroy"]:
    require(climate + "basemvp/presenter/BasePresenter;", method, "()V")
assert ".switchSeatHeat:" in cls(climate + "window/view/SeatVentHeatContainer;")
assert ".switchSeatVent:" in cls(climate + "window/view/SeatVentHeatContainer;")
assert ".switchRecycleMode:" in cls(climate + "window/view/FrontAirContainer;")
assert ".switchWindowDefroster:" in cls(climate + "window/view/FrontAirContainer;")
print(f"Climate contract passed: {checks} signatures, base class and four callbacks")
