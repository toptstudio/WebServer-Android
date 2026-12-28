#!/usr/bin/env python3
"""Remove only standalone, non-technical AI status comments."""
import argparse, re
from pathlib import Path
EXT={".java",".js",".mjs",".cjs",".ts",".tsx",".jsx",".css",".html",".htm",".xml",".py",".sh",".bash",".jsonc"}
STATUS=r"(?:added it|done it|updated this|fixed this section|changes made by (?:ai|chatgpt)|added this function|updated by (?:ai|chatgpt)|changes completed)"
RX=[re.compile(r"\\s*//\\s*"+STATUS+r"\\s*",re.I),re.compile(r"\\s*/\\*\\s*"+STATUS+r"\\s*\\*/\\s*",re.I),re.compile(r"\\s*<!--\\s*"+STATUS+r"\\s*-->\\s*",re.I),re.compile(r"\\s*#\\s*"+STATUS+r"\\s*",re.I)]
def main():
 p=argparse.ArgumentParser();p.add_argument("roots",nargs="+",type=Path);p.add_argument("--report",required=True,type=Path);a=p.parse_args();removed=[]
 for root in a.roots:
  if not root.exists():continue
  for f in ([root] if root.is_file() else root.rglob("*")):
   if not f.is_file() or f.suffix.lower() not in EXT:continue
   try: src=f.read_text(encoding="utf-8")
   except (OSError,UnicodeDecodeError):continue
   keep=[];changed=False
   for n,line in enumerate(src.splitlines(keepends=True),1):
    if any(rx.fullmatch(line.rstrip("\\r\\n")) for rx in RX):removed.append(str(f)+":"+str(n));changed=True
    else:keep.append(line)
   if changed:f.write_text("".join(keep),encoding="utf-8")
 a.report.parent.mkdir(parents=True,exist_ok=True)
 detail="\\n".join("- "+x for x in removed) if removed else "- No matching comments found."
 a.report.write_text("# AI status-comment cleanup\\n\\nRemoved: "+str(len(removed))+"\\n\\n"+detail+"\\n",encoding="utf-8")
 print("Removed",len(removed),"meaningless AI status comment(s).")
if __name__=="__main__":main()
