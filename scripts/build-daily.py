# Builds app/src/main/resources/mashhad-daily.txt from source collections.
# No text is typed into the app by hand: an ayah is copied by its number, and a hadith is kept only when
# its words are found, as whole words, inside one of the source collections. The wording and vowel marks
# shown in the app are the source's own.
#
# Usage: python3 scripts/build-daily.py <folder with the source files> <output file>
# Source files (see docs/TRIAL-0.6.0.md for where they come from):
#   q_ara-quransimple.json                      Quran, Tanzil simple text
#   bukhari.json muslim.json tirmidhi.json      hadith collections
#   q_abudawud.json q_ibnmajah.json
import json, re, sys, unicodedata
S=sys.argv[1].rstrip('/')+'/'
MARKS=re.compile('[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]')
def norm_char(c):
    if MARKS.match(c): return ''
    if c in 'أإآٱ': return 'ا'
    if c=='ى': return 'ي'
    if c=='ة': return 'ه'
    if c=='ؤ': return 'و'
    if c=='ئ': return 'ي'
    if unicodedata.category(c)[0] in 'LN': return c
    return ' '
def norm_map(text):
    out=[];idx=[]
    for i,c in enumerate(text):
        n=norm_char(c)
        if n=='': continue
        if n==' ':
            if out and out[-1]==' ': continue
        out.append(n); idx.append(i)
    return ''.join(out), idx
def norm(t): return norm_map(t)[0].strip()

q=json.load(open(S+'q_ara-quransimple.json',encoding='utf-8'))['quran']
ay={(a['chapter'],a['verse']):a['text'] for a in q}
AYAT=[(2,152),(2,153),(2,186),(2,45),(3,8),(3,139),(3,173),(7,199),(8,46),(9,51),(11,115),(13,28),(14,7),(16,90),(16,97),(16,128),(17,82),(20,114),(21,87),(25,74),(29,45),(29,69),(33,56),(33,70),(39,10),(39,53),(40,60),(41,34),(49,10),(55,60),(57,4),(64,11),(93,5),(93,11),(94,5),(2,286),(3,200),(13,11),(31,17),(31,18),(49,12),(59,18),(63,9),(73,20),(2,277),(18,46)]
SURA={2:'البقرة',3:'آل عمران',7:'الأعراف',8:'الأنفال',9:'التوبة',11:'هود',13:'الرعد',14:'إبراهيم',16:'النحل',17:'الإسراء',18:'الكهف',20:'طه',21:'الأنبياء',23:'المؤمنون',25:'الفرقان',29:'العنكبوت',31:'لقمان',33:'الأحزاب',39:'الزمر',40:'غافر',41:'فصلت',49:'الحجرات',55:'الرحمن',57:'الحديد',59:'الحشر',63:'المنافقون',64:'التغابن',65:'الطلاق',73:'المزمل',93:'الضحى',94:'الشرح'}
out=[]
for s,a in AYAT:
    t=ay[(s,a)].replace('۞','').strip()
    if a==1 and s!=1: t=re.sub(r'^بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ\s*','',t)
    if len(norm(t))<=150: out.append(('A',t,f'سورة {SURA[s]} · الآية {a}'))
    else: print('LONG ayah skipped',s,a,len(norm(t)),file=sys.stderr)

books=[('bukhari','البخاري'),('muslim','مسلم'),('tirmidhi','الترمذي'),('abudawud','أبو داود'),('ibnmajah','ابن ماجه')]
data=[]
for f,name in books:
    fn=S+(f+'.json' if f in('bukhari','muslim','tirmidhi') else 'q_'+f+'.json')
    for h in json.load(open(fn,encoding='utf-8'))['hadiths']:
        n,idx=norm_map(h['arabic'])
        data.append((name,h['idInBook'],h['arabic'],n,idx))
CAND=open(__file__.rsplit('/',1)[0]+'/hadith-candidates.txt',encoding='utf-8').read().strip().split('\n')
miss=0
for c in CAND:
    c=c.strip()
    if not c: continue
    key=norm(c)
    hit=None
    for name,num,orig,n,idx in data:
        p=n.find(key)
        if p>=0:
            # whole words only
            if (p>0 and n[p-1]!=' ') or (p+len(key)<len(n) and n[p+len(key)]!=' '): continue
            start=idx[p]; end=idx[p+len(key)-1]+1
            while end<len(orig) and MARKS.match(orig[end]): end+=1
            span=re.sub(r'\s+',' ',orig[start:end]).strip()
            span=re.sub(r'\s+([،؛.:])',r'\1',span)
            hit=(span,f'رواه {name}'); break
    if hit: out.append(('H',)+hit)
    else: miss+=1; print('NOT FOUND:',c,file=sys.stderr)
print(len([o for o in out if o[0]=='A']),'ayat',len([o for o in out if o[0]=='H']),'hadith',miss,'missed',file=sys.stderr)
with open(sys.argv[2],'w',encoding='utf-8') as f:
    for k,t,src in out: f.write(f'{k}|{src}|{t}\n')
