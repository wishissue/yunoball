# Replaces dead (404/410) icon and screenshot links with files from the app's own repo.
import json,os,re,sys,subprocess,tempfile,urllib.request,urllib.error,urllib.parse
from concurrent.futures import ThreadPoolExecutor
IMG=re.compile(r'\.(png|jpe?g|webp)$',re.I)
ICON=[r'images/store/icon-512\.png$',r'fastlane/.*en-US/images/icon\.png$',r'ic_launcher-playstore\.png$',r'mipmap-xxxhdpi[^/]*/ic_launcher\.(png|webp)$',
      r'(^|/)(app_?)?(icon|logo)(-512)?\.(png|webp)$',r'mipmap-xxhdpi[^/]*/ic_launcher\.(png|webp)$',r'(^|/)(icon|logo)\.svg$',r'^[^/]+\.svg$']
def dead(u):
    if not u: return True
    try: urllib.request.urlopen(urllib.request.Request(u,method='HEAD'),timeout=12); return False
    except urllib.error.HTTPError as e: return e.code in (404,410)
    except Exception: return False   # unreachable is not proof: keep the link
def files(repo):
    with tempfile.TemporaryDirectory() as d:
        env={**os.environ,'GIT_TERMINAL_PROMPT':'0'}
        try:
            subprocess.run(['git','clone','-q','--depth','1','--filter=blob:none','--no-checkout',repo,d],check=True,env=env,timeout=40,capture_output=True)
            git=lambda *a: subprocess.check_output(['git','-C',d,'-c','core.quotepath=off',*a],text=True,env=env,timeout=20)
            return git('rev-parse','--abbrev-ref','HEAD').strip(), git('ls-tree','-r','--name-only','HEAD').splitlines()
        except Exception: return None,[]
def fix(a):
    bad_icon=dead(a.get('icon',''))
    shots=a.get('shots') or []
    bad=[s for s in shots if dead(s)]
    if not bad_icon and not bad: return 0
    if bad: a['shots']=[s for s in shots if s not in bad]
    if not a['id'].startswith('https://github.com/'): return 0
    br,fs=files(a['id'])
    raw=lambda p: a['id'].replace('github.com','raw.githubusercontent.com')+'/'+br+'/'+urllib.parse.quote(p)
    if bad_icon:
        for pat in ICON:
            m=[f for f in fs if re.search(pat,f,re.I)]
            if m: a['icon']=raw(min(m,key=len)); break
    if bad and not a['shots']:
        m=[f for f in fs if IMG.search(f) and re.search(r'screenshot|phonescreenshots|tvscreenshots|^(images|screens)/[^/]+$',f,re.I) and not re.search(r'icon|logo|banner|button|badge',f,re.I)]
        a['shots']=[raw(f) for f in sorted(m)[:4]]
    return 1
def repair(apps):
    with ThreadPoolExecutor(16) as x: return sum(x.map(fix,apps))
if __name__=='__main__':
    p=sys.argv[1]; apps=json.load(open(p)); print('repaired',repair(apps))
    json.dump(apps,open(p,'w'),separators=(',',':'),ensure_ascii=False)
