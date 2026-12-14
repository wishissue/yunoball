# Starter list from Orion-Data: phone/TV apps with a public repo; cracks and patched apps left out.
import json,re,urllib.request
src=json.load(urllib.request.urlopen('https://raw.githubusercontent.com/RookieEnough/Orion-Data/data/apps.json'))
bad=re.compile(r'morphe|re-?vanced?|community-builds|prem\b|prem$|crack|\bmod\b|unlock|patch|netmirror|aliucord|aluicord|revenge|purrfect|wa ?enhancer|refreezer|streamflix|cncverse|orion-store|piko',re.I)
# Open-source apps the name filter catches by mistake.
ok=('crackededed/xtra','rookieenough/orion-store','delwarcracker/gamedialer','morpheapp/microg-re','btimofeev/unipatcher')
out=[];seen=set()
for a in src:
    if str(a.get('platform')).lower() not in ('android','tv'): continue
    if not any(k in str(a.get('githubRepo') or a.get('repoUrl') or '').lower() for k in ok) and bad.search(' '.join(str(a.get(k,'')) for k in ('name','githubRepo','gitlabRepo','repoUrl'))): continue
    gh,gl,u=(a.get('githubRepo') or '').strip('/'),(a.get('gitlabRepo') or '').strip('/'),a.get('repoUrl') or ''
    if gh: link=gh if gh.startswith('http') else 'https://github.com/'+gh
    elif gl: link=gl if gl.startswith('http') else 'https://gitlab.com/'+gl
    elif re.match(r'https://(github\.com|codeberg\.org|gitlab\.com)/[^/]+/[^/#?]+/?$',u): link=u
    else: continue
    link=link.rstrip('/').removesuffix('.git')
    key=(link.lower(),a['platform'])
    if key in seen: continue
    seen.add(key)
    v=str(a.get('version',''))
    out.append({'id':link,'pkg':a.get('packageName',''),'name':a['name'].strip(),'by':a.get('author',''),'sum':a.get('description','')[:400],'cat':a.get('category','Utility').title(),
      'tv':a['platform']=='TV','icon':a.get('icon',''),'shots':a.get('screenshots',[])[:3],'ver':'' if v=='Latest' else v.lstrip('v'),'size':a.get('size',''),'builds':[]})
json.dump(out,open('app/src/main/assets/seed.json','w'),separators=(',',':'),ensure_ascii=False)
print(len(out),'of',len(src))

import sys; sys.path.insert(0,'catalog')
from images import repair
print('images repaired:',repair(out))
json.dump(out,open('app/src/main/assets/seed.json','w'),separators=(',',':'),ensure_ascii=False)
