import json,glob,importlib.util,os,re,sys
HERE=os.path.dirname(os.path.abspath(__file__))
out=HERE+'/../../src/main/resources/assets/lockout/lang'; os.makedirs(out,exist_ok=True)
en={};de={}
for f in ('objlang','rewlang','marketlang','forcelang'):
    x=json.load(open(os.path.join(HERE,f+'.json'))); en.update(x[0]); de.update(x[1])
for f in sorted(glob.glob(os.path.join(HERE,'ui*.py'))):
    ns={}; exec(open(f).read(),ns)
    for k,(a,b) in ns['L'].items(): en[k]=a; de[k]=b
assert en.keys()==de.keys()
for n,d in (('en_us',en),('de_de',de)): json.dump(dict(sorted(d.items())),open(f'{out}/{n}.json','w'),indent='\t',ensure_ascii=False)
bad=[k for k in en if en[k].count('%s')!=de[k].count('%s')]
print(len(en),'keys; placeholder mismatch',bad, 'dash' ,[k for k in en if '—' in en[k]+de[k]])
