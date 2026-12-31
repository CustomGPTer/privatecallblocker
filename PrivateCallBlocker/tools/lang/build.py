"""Turns tools/lang/*.txt into Android wording files, and stops on anything missing, extra or with the wrong gaps.
Each line is key|text. "P key|one=..|other=.." is a plural and "A key" starts a list, one "- item" a line."""
import re,sys,os
R='app/src/main/res/'; DIR={'de':'de','es':'es','fr':'fr','id':'in','it':'it','pt':'pt-rBR','ru':'ru','tr':'tr','hi':'hi','zh':'b+zh+Hans'}
CATS={'de':'one other','es':'one many other','fr':'one many other','id':'other','it':'one many other','pt':'one many other','ru':'one few many other','tr':'one other','hi':'one other','zh':'other'}
en=open(R+'values/strings.xml').read(); un=lambda t:t.replace("\\'","'").replace('\\"','"').replace('&amp;','&')
S={k:un(v) for k,v in re.findall(r'<string name="(\w+)">(.*?)</string>',en,re.S)}
P={k:dict(re.findall(r'quantity="(\w+)">(.*?)</item>',v,re.S)) for k,v in re.findall(r'<plurals name="(\w+)">(.*?)</plurals>',en,re.S)}
A={k:re.findall(r'<item>(.*?)</item>',v,re.S) for k,v in re.findall(r'<string-array name="(\w+)">(.*?)</string-array>',en,re.S)}
gap=lambda t:sorted(re.findall(r'%(?:\d\$)?[sd]',t)); bad=0
def esc(t): return t.replace('&','&amp;').replace('<','&lt;').replace("'","\\'").replace('"','\\"')
def say(*a):
    global bad; bad+=1; print(*a)
for c in sys.argv[1:] or [x for x in DIR if os.path.exists(f'tools/lang/{x}.txt')]:
    s,p,a,cur={},{},{},None
    for n,l in enumerate(open(f'tools/lang/{c}.txt',encoding='utf-8'),1):
        l=l.rstrip('\n')
        if not l: continue
        if l.startswith('- '): a[cur].append(l[2:]); continue
        if l.startswith('A '): cur=l[2:].strip(); a[cur]=[]; continue
        if l.startswith('P '): k,*q=l[2:].split('|'); p[k]=dict(x.split('=',1) for x in q); continue
        if '|' not in l: say(c,n,'no key:',l); continue
        k,v=l.split('|',1)
        if k in s: say(c,'twice:',k)
        s[k]=v
    for k in S:
        if k not in s: say(c,'missing',k)
        elif gap(s[k])!=gap(S[k]): say(c,'gaps',k,s[k])
        elif not s[k].strip(): say(c,'empty',k)
    for k in s:
        if k not in S: say(c,'extra',k)
    for k in P:
        if k not in p: say(c,'missing plural',k); continue
        if 'many' in CATS[c].split() and 'many' not in p[k]: p[k]['many']=p[k]['other']
        if set(p[k])!=set(CATS[c].split()): say(c,'plural forms',k,sorted(p[k]))
        for q,t in p[k].items():
            if gap(t)!=gap(P[k]['other']) and not(q=='one' and gap(t)==gap(P[k].get('one',''))): say(c,'plural gaps',k,q,t)
    for k in A:
        if len(a.get(k,[]))!=len(A[k]): say(c,'list',k,len(a.get(k,[])),'of',len(A[k]))
    d=R+'values-'+DIR[c]; os.makedirs(d,exist_ok=True)
    o=['<?xml version="1.0" encoding="utf-8"?>','<!-- SPDX-License-Identifier: GPL-3.0-only -->','<!-- Made from tools/lang/%s.txt by tools/lang/build.py. Change the text there. -->'%c,'<resources>']
    o+=[f'    <string name="{k}">{esc(s[k])}</string>' for k in S if k in s]
    for k in P:
        if k in p: o+=[f'    <plurals name="{k}">']+[f'        <item quantity="{q}">{esc(p[k][q])}</item>' for q in CATS[c].split() if q in p[k]]+['    </plurals>']
    for k in A:
        if k in a: o+=[f'    <string-array name="{k}">']+[f'        <item>{esc(i)}</item>' for i in a[k]]+['    </string-array>']
    open(d+'/strings.xml','w',encoding='utf-8').write('\n'.join(o+['</resources>',''])); print(c,len(s),'strings',len(p),'plurals',len(a),'lists')
sys.exit(1 if bad else 0)
