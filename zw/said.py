import sys,collections
t=[l.rstrip('\n').split('\t') for l in open(sys.argv[1],encoding='utf8')]
for f in sys.argv[2:]:
    u=[l.rstrip('\n').split('\t') for l in open(f,encoding='utf8')]; assert len(t)==len(u); D=collections.OrderedDict()
    for a,b in zip(t,u):
        assert a[:2]==b[:2]; k=D.setdefault(a[0],[0,0,0,None]); k[0]+=1
        if a[2:]!=b[2:]:
            k[1]+=1; k[2]+=sum(x.split(' ')[1:]!=y.split(' ')[1:] for x,y in zip(a[2:],b[2:]))
            if k[3] is None or a[1]=='2027-07-15': k[3]=(a[1],[x.split(' ')[0] for x in a[2:]],[y.split(' ')[0] for y in b[2:]])
    print('==',f,'against',sys.argv[1])
    for k,v in D.items(): print('  %-34s %3d of %d days differ, %4d moments moved %s'%(k,v[1],v[0],v[2],'' if not v[3] else 'e.g. %s right %s, shown %s'%v[3]))
