import json, os, re, urllib.request, urllib.parse
def get(u):
    h={'User-Agent':'yunoball'}
    if u.startswith('https://api.github.com/') and os.getenv('GITHUB_TOKEN'): h['Authorization']='Bearer '+os.environ['GITHUB_TOKEN']
    return json.load(urllib.request.urlopen(urllib.request.Request(u,headers=h),timeout=120))
def lines(f): return [l.strip() for l in open(f) if l.strip() and not l.startswith('#')]
def en(d): return (d or {}).get('en-US') or next(iter((d or {}).values()),'')

def from_repo(url):
    p=[x.strip() for x in url.split('|')]
    link,cat,tv=p[0].rstrip('/'),(p+['Other'])[1],'tv' in p[2:]
    u=urllib.parse.urlparse(link); path=u.path.strip('/')
    if u.netloc=='gitlab.com':
        r=get(f'https://gitlab.com/api/v4/projects/{urllib.parse.quote(path,safe="")}/releases')[0]
        files=[(a['name'],a.get('direct_asset_url') or a['url'],'') for a in r['assets']['links']]
    else:
        api={'github.com':'https://api.github.com/repos','codeberg.org':'https://codeberg.org/api/v1/repos'}[u.netloc]
        r=get(f'{api}/{path}/releases/latest')
        files=[(a['name'],a['browser_download_url'],(a.get('digest') or '').replace('sha256:','')) for a in r['assets']]
    builds=[]
    for n,d,h in files:
        if not n.lower().endswith('.apk'): continue
        abi=[a for a in ('arm64-v8a','armeabi-v7a','x86_64','x86') if re.search(a+r'(?![_\w])',n)]
        builds.append({'abi':abi,'url':d,'sha':h,'code':0})
    if not builds: raise ValueError('no APK in latest release')
    builds.sort(key=lambda b:'universal' not in b['url'].lower())
    x=dict(q.split('=',1) for q in p[2:] if '=' in q)
    if 'shots' in x: x['shots']=[u for u in x['shots'].split(',') if u.startswith('https://')]
    if 'icon' in x or 'shots' in x: x['fixed']=True   # pictures chosen by hand win over Orion's
    return {'updated':(r.get('published_at') or r.get('released_at') or '')[:10],'notes':(r.get('body') or '')[:1500],'id':link,'pkg':'','name':path.split('/')[-1],'sum':'From '+u.netloc+'/'+path,'cat':cat,'tv':tv,'icon':'','ver':r['tag_name'].lstrip('v'),'builds':builds,**x}

def from_fdroid(base):
    for pkg,a in get(base+'/index-v2.json')['packages'].items():
        m=a['metadata']; vs=sorted(a['versions'].values(),key=lambda v:-v['manifest']['versionCode'])
        vs=[v for v in vs if not v.get('releaseChannels')]
        if not vs: continue
        builds,seen=[],set()
        for v in vs:
            abi=v['manifest'].get('nativecode',[])
            if tuple(abi) in seen: continue
            seen.add(tuple(abi))
            builds.append({'abi':abi,'url':base+v['file']['name'],'sha':v['file']['sha256'],'code':v['manifest']['versionCode']})
        icon=en(m.get('icon'))
        feats=[f['name'] for f in vs[0]['manifest'].get('features',[])]
        yield {'id':pkg,'pkg':pkg,'name':en(m.get('name')) or pkg,'sum':en(m.get('summary')),'cat':(m.get('categories') or ['Other'])[0],
               'tv':'android.software.leanback' in feats,'icon':base+icon['name'] if icon else '','ver':vs[0]['manifest'].get('versionName',''),'builds':builds}

apps,seen,bad=[],set(),[]
def add(a):
    if a['id'] not in seen: seen.add(a['id']); apps.append(a)
    elif a.get('tv'):
        for x in apps:
            if x['id']==a['id']: x['tv']=True
for l in lines('catalog/sources.txt'):
    try: add(from_repo(l))
    except Exception as e: bad.append(f'{l}: {e}')
for base in lines('catalog/repos.txt'):
    try:
        for a in from_fdroid(base.rstrip('/')): add(a)
    except Exception as e: bad.append(f'{base}: {e}')
pk={a['pkg'] for a in apps if a['pkg']}
# Pull Orion's current list on every run, so new apps arrive by themselves. If that fails, use the saved list.
import os,subprocess,sys
if os.environ.get('REFRESH_SEED'):
    try: subprocess.run([sys.executable,'catalog/seed.py'],check=True,timeout=1500)
    except Exception as e: print('Orion refresh failed, using saved list:',e)
seed=json.load(open('app/src/main/assets/seed.json'))
# Apps listed in sources.txt keep their fresh download links and borrow Orion's name, pictures and text.
info={x['id'].lower():x for x in seed}
for a in apps:
    o=info.get(a['id'].lower())
    if o:
        for k in ('pkg','name','by','sum','icon','shots','size'):
            if o.get(k) and not (a.get('fixed') and k in ('icon','shots')): a[k]=o[k]
pk={a['pkg'] for a in apps if a['pkg']}; ids={a['id'].lower() for a in apps}
own=len(apps)
for a in seed:
    if a['id'].lower() not in ids and a['pkg'] not in pk: add(a)
print('\n'.join(bad)); print(len(apps),'apps')
if len(apps)<100: raise SystemExit('too few apps, keeping the old catalog')
import sys; sys.path.insert(0,'catalog')
from images import repair
print('images repaired:',repair(apps[:own]))
# Resolve GitHub downloads here, so phones don't spend their 60 requests an hour. Oldest checks go first.
import time
try: old={a['id']:a for a in get('https://raw.githubusercontent.com/'+os.getenv('GITHUB_REPOSITORY','wishissue/yunoball')+'/data/catalog.json')}
except Exception: old={}
todo=[a for a in apps if not a['builds'] and a['id'].startswith('https://github.com/')]
for a in todo:
    for k in ('builds','ver','updated','notes','checked'):
        if old.get(a['id'],{}).get(k): a[k]=old[a['id']][k]
todo.sort(key=lambda a:a.get('checked',0))
for a in todo[:700]:
    try:
        r=from_repo(a['id']); a.update({k:r[k] for k in ('builds','ver','updated','notes')})
    except Exception as e:
        if any(c in str(e) for c in ('403','429')): break
    a['checked']=int(time.time())
json.dump(apps,open('catalog.json','w'),separators=(',',':'),ensure_ascii=False)
