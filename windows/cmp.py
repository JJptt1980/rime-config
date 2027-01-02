import sys
a,b=[[l.rstrip('\n').split('\t') for l in open(f)] for f in sys.argv[1:3]]
print('第一個相同',sum(x[1:2]==y[1:2] for x,y in zip(a,b)),'/',len(a),'前五全同',sum(x==y for x,y in zip(a,b)))
for x,y in zip(a,b):
    if x!=y: print(x,y[1:])
