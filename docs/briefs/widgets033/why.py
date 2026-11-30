import sys,collections
def load(p):
    d={}
    for l in open(p,encoding='utf-8'):
        f=l.rstrip('\n').split('\t')
        if len(f)==3: d[f[0]]=(f[1],f[2])
    return d
b=load(sys.argv[1]); a=load(sys.argv[2])
ch_ok=[k for k in a if k in b and a[k][0]!=b[k][0] and b[k][1]=='ok']
def cfg(k): return k.rsplit(' ',1)[0]
lowcfg=set(cfg(k) for k in b if b[k][1]=='LOW')
expl=[k for k in ch_ok if cfg(k) in lowcfg]
print('changed though ok:',len(ch_ok),' same options under the floor at another moment:',len(expl))
rest=[k for k in ch_ok if cfg(k) not in lowcfg]
c=collections.Counter(k.split(' ')[0]+' '+k.split(' ')[1] if not k.startswith('mix') else 'mix '+k.split(' ')[2] for k in rest)
for k,v in c.most_common(30): print(v,k)
for k in rest[:30]: print('  ',k)
