"""Insert extra Q: lines into cards. usage: add_q.py <cards_dir> <patch.txt>  (patch lines: "card_id | question")"""
import sys
from pathlib import Path
folder, patch = Path(sys.argv[1]), Path(sys.argv[2])
extra = {}
for line in patch.read_text(encoding="utf-8").splitlines():
    if line.strip() and not line.startswith("#"):
        cid, q = [x.strip() for x in line.split("|", 1)]
        extra.setdefault(cid, []).append(q)
done = set()
for f in sorted(folder.glob("[0-9]*.txt")):
    out, cur = [], None
    lines = f.read_text(encoding="utf-8").splitlines()
    for i, line in enumerate(lines):
        if line.startswith("## "):
            cur = line[3:].split("|")[0].strip()
        out.append(line)
        nxt = lines[i + 1] if i + 1 < len(lines) else ""
        # after the last Q: line of the card
        if cur in extra and line.startswith("Q:") and not nxt.startswith("Q:"):
            have = {l[2:].strip().lower() for l in lines if l.startswith("Q:")}
            out += [f"Q: {q}" for q in extra[cur] if q.lower() not in have]
            done.add(cur)
    f.write_text("\n".join(out) + "\n", encoding="utf-8")
missing = set(extra) - done
print("patched", len(done), "cards; unknown:", sorted(missing))
