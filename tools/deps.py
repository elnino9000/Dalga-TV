from pathlib import Path
import zipfile,subprocess,concurrent.futures,hashlib
dest=Path('deps')
dest.mkdir(exist_ok=True)
g='https://dl.google.com/dl/android/maven2/'
m='https://repo.maven.apache.org/maven2/'
urls=[]
def add(group,name,v,ext='aar'):
    urls.append((g if group.startswith('androidx') else m)+group.replace('.','/')+'/'+name+'/'+v+'/'+name+'-'+v+'.'+ext)
for mod in 'exoplayer exoplayer-hls exoplayer-dash common container datasource decoder extractor database'.split():
    add('androidx.media3','media3-'+mod,'1.5.1')
for group,v in [('core','1.8.0'),('exifinterface','1.3.6'),('collection','1.2.0'),('annotation','1.6.0'),('versionedparcelable','1.1.1'),('tracing','1.1.0'),('concurrent','1.1.0')]:
    name='concurrent-futures' if group=='concurrent' else group
    add('androidx.'+group,name,v,'jar' if group in ('annotation','collection','concurrent') else 'aar')
add('com.google.guava','guava','33.3.1-android','jar')
add('com.google.guava','failureaccess','1.0.2','jar')
add('org.jetbrains.kotlin','kotlin-stdlib','1.9.24','jar')
add('org.jetbrains','annotations','23.0.0','jar')
def get(url):
    p=dest/url.split('/')[-1]
    if not p.exists():subprocess.run(['curl','-fsSL','--retry','2','--max-time','60',url,'-o',str(p)],check=True)
    if p.suffix=='.aar':p.with_suffix('.jar').write_bytes(zipfile.ZipFile(p).read('classes.jar'))
    print(p,flush=True)
with concurrent.futures.ThreadPoolExecutor(6) as ex:list(ex.map(get,urls))
