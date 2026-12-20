import sys
sys.path.insert(0,'/home/claude/vexx-src/vexx-client/tools')
import yarn_check as y
cls=y.load('/tmp/ext/yarn/mappings')
inter={}
for c in cls: pass
def show(cname, *members):
    full=[c for c in cls if c.endswith('/'+cname) or c==cname]
    if not full: print("NO CLASS",cname); return
    for c in full:
        d=cls[c]
        for m in members:
            r=[(k,v) for k,v in d['methods'].items() if k==m]
            f=[(k,v) for k,v in d['fields'].items() if k==m]
            print(f"{c.split('/')[-1]}.{m}:", r[0][1] if r else (f[0][1] if f else "-- not declared here"))
if __name__=="__main__":
    show(sys.argv[1], *sys.argv[2:])
