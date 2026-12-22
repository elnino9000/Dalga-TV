"""Generate unique regional aliases from iptv-org/database and iptv-org/epg API exports."""
from collections import defaultdict
from pathlib import Path
import json, re, sys, unicodedata

def norm(text):
    return ''.join(x for x in unicodedata.normalize('NFD',text.lower().replace('+','plus')) if x.isalnum())

def build(folder):
    def data(name):
        return json.loads((folder / (name+'.json')).read_text())
    ids={row[0] for row in json.loads(Path('assets/stations.json').read_text())}
    sports={c['id']:c for c in data('channels') if c['id'] in ids}
    groups=defaultdict(set)
    for key,c in sports.items():
        groups[key].update([c['name'], *c['alt_names']])
    for g in data('guides'):
        if g['channel'] in sports and g['site_name']:
            groups[g['channel']].add(g['site_name'])
    owners=defaultdict(set)
    for key,labels in groups.items():
        for label in labels:
            owners[key.split('.')[-1],norm(label)].add(key)
    result=[]
    for key,labels in sorted(groups.items()):
        c=sports[key]
        seen={norm(c['name'])}
        aliases=[]
        for name in sorted(labels):
            n=norm(name)
            if (len(n)<4 or len(name)>80 or n in seen or len(owners[key.split('.')[-1],n])>1
                    or re.findall('[0-9]+',n)!=re.findall('[0-9]+',norm(c['name']))
                    or re.search('uhd|ultrahd|4k|https|www',n) or n in ('sports','sport','football','channel','soccer','live')):
                continue
            aliases.append(name)
            seen.add(n)
        if aliases:
            result.append([key,*aliases])
    print(len(result),sum(len(row)-1 for row in result))
    Path('assets/guide_aliases.json').write_text(json.dumps(result,ensure_ascii=False,separators=(',',':'))+'\n')

if __name__=='__main__':
    build(Path(sys.argv[1]))
