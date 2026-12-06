import sys,collections
def load(p):
    d={}
    for l in open(p,encoding='utf-8'):
        f=l.rstrip('\n').split('\t')
        if len(f)==3: d[f[0]]=(f[1],f[2])
    return d
b=load(sys.argv[1]); a=load(sys.argv[2])
common=[k for k in a if k in b]
print('before',len(b),'after',len(a),'common',len(common))
same=sum(1 for k in common if a[k][0]==b[k][0])
ch_low=[k for k in common if a[k][0]!=b[k][0] and b[k][1]=='LOW']
ch_ok=[k for k in common if a[k][0]!=b[k][0] and b[k][1]=='ok']
still=[k for k in common if a[k][1]=='LOW']
same_low=[k for k in common if a[k][0]==b[k][0] and b[k][1]=='LOW']
print('same picture',same,'| changed, was under the floor',len(ch_low),'| changed, was not',len(ch_ok),'| under the floor after',len(still),'| unchanged though under the floor before',len(same_low))
c=collections.Counter()
for k in ch_ok:
    t=k.split(' ')
    c[(t[0] if not k.startswith('mix') else 'mix', t[1] if not k.startswith('mix') else t[2])]+=1
for k,v in c.most_common(40): print('  changed though ok before:',v,k)
for k in ch_ok[:int(sys.argv[3]) if len(sys.argv)>3 else 12]: print('   e.g.',k)
print('after LOW total (all names):',sum(1 for k in a if a[k][1]=='LOW'), [k for k in a if a[k][1]=='LOW'][:5])
