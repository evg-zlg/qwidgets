"""Check the B216 cluster metadata and artwork methods used by ClusterMediaHook."""
import sys

owner = "Lcom/tinnove/systemservice/interactive/media/DoubleMediaManager;"
required = {
    ("sendMediaSource", "(Ljava/lang/String;)V"),
    ("sendMediaPlayTime", "(III)V"),
    ("sendMediaAlbumPath", "(ILjava/lang/String;Ljava/lang/String;)V"),
    ("sendAlbumData", "(ILjava/lang/String;[B)V"),
}
inside = False
for line in sys.stdin:
    if line.startswith("  Class descriptor"):
        inside = line.split("'")[1] == owner
        name = None
    elif inside and line.startswith("      name "):
        name = line.split("'")[1]
    elif inside and line.startswith("      type "):
        required.discard((name, line.split("'")[1]))
if required:
    sys.exit(f"Missing B216 cluster methods {required}")
print("B216 cluster media DEX contract passed")
