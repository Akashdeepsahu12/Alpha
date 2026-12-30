"""Render the seven Alpha Archify candidates offline with Python 3.10+."""
import json
from html import escape
from pathlib import Path

ROOT = Path(__file__).resolve().parent
PAPER = '#f5f5f5'
INK = '#2d3142'
MUTED = '#4f5d75'
ACCENT = '#bf4520'
CSS = """
*{box-sizing:border-box}body{background:#f5f5f5;color:#2d3142;margin:0 auto;max-width:1392px;padding:28px clamp(16px,4vw,56px) 56px;font:17px/1.55 Geist,Arial,sans-serif}
nav,footer{display:flex;flex-wrap:wrap;gap:16px;align-items:center;justify-content:space-between;border-bottom:1px solid #bfc0c0;padding:0 0 18px}
nav,footer,.num{font:600 13px/1.5 "Geist Mono",Consolas,monospace;text-transform:uppercase;letter-spacing:.09em}
a{color:#2e5aa8;text-underline-offset:4px}a:hover{color:#bf4520}a:focus-visible,[tabindex]:focus-visible{outline:3px solid #bf4520;outline-offset:3px}
h1{font:400 clamp(40px,5vw,72px)/1.07 "Instrument Serif",Georgia,serif;margin:32px 0 12px;letter-spacing:-.035em}
p{margin:0 0 20px;color:#4f5d75;max-width:84ch}figure{margin:28px 0;overflow-x:auto;border-block:1px solid #bfc0c0}
svg{display:block;min-width:1280px;width:100%}svg text{fill:#2d3142;font:600 19px Geist,Arial,sans-serif}
svg .tag,svg .meta,svg .label{font:600 13px "Geist Mono",Consolas,monospace;letter-spacing:1px;fill:#4f5d75}
svg .meta{font-size:15px;white-space:pre;font-weight:400;letter-spacing:0}svg .label{font-size:12px;letter-spacing:.5px}
svg .field{font-size:15px;font-weight:400}svg .hot,.num{color:#bf4520;fill:#bf4520}
.notes{display:grid;grid-template-columns:1.12fr 1fr .95fr;gap:32px}h2{font-size:19px;line-height:1.2;margin:10px 0}
footer{margin-top:32px;border-top:1px solid #bfc0c0;padding-top:20px;justify-content:flex-start;text-transform:none;letter-spacing:0;overflow-wrap:anywhere}
@media(max-width:760px){.notes{display:block}nav{gap:12px}}
@media print{body{padding:0}svg{min-width:0}figure{overflow:visible;break-inside:avoid}nav,footer{display:none}}
"""
LAYOUTS = {'architecture': ('components','connections'), 'workflow': ('nodes','edges'),
           'dataflow': ('nodes','flows'), 'lifecycle': ('states','transitions'),
           'erd': ('entities','relationships'), 'sequence': ('participants','messages')}


def rect(x,y,w,h,fill=PAPER,stroke='none',radius=0):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{radius}" fill="{fill}" stroke="{stroke}"/>'


def text(x,y,label,style='',align='start'):
    return f'<text x="{x}" y="{y}" class="{style}" text-anchor="{align}">{escape(label)}</text>'


def arrow(path,edge,x,y):
    variant=edge['variant']
    dash=' stroke-dasharray="5 4"' if variant in ('optional','return') else ''
    color=ACCENT if variant=='emphasis' else MUTED
    marker='focus' if variant=='emphasis' else 'arrow'
    label=edge['label']
    assert len(label)<=14
    w=8*len(label)+16
    return (f'<path d="{path}" fill="none" stroke="{color}" stroke-width="1.6"{dash} marker-end="url(#{marker})"/>'
            +rect(x-w//2,y-14,w,20)+text(x,y,label,'label','middle'))


def network(nodes,edges):
    svg=''
    for e in edges:
        a,b=nodes[e['from']],nodes[e['to']]
        x,y=a['pos']
        u,v=b['pos']
        if y==v and abs(u-x)>420:
            path=f'M{x+156} {y+116} v36 q0 8 8 8 H{u+148} q8 0 8 -8 v-36'
            svg+=arrow(path,e,640,y+148)
        elif y==v:
            start,end=(x+312,u) if x<u else (x,u+312)
            svg+=arrow(f'M{start} {y+56} H{end}',e,(start+end)//2,y+44)
        elif x==u:
            start,end=(y+116,v) if y<v else (y,v+116)
            svg+=arrow(f'M{x+156} {start} V{end}',e,x+204,(start+end)//2+4)
        else:
            # The scheduler and the partner pull enter the adjoining row from below.
            end=u+76
            turn=1 if u>x else -1
            start=x+156+turn*116
            mid=y-44
            svg+=arrow(f'M{start} {y} V{mid+8} q0 -8 {turn*8} -8 H{end-turn*8} q{turn*8} 0 {turn*8} -8 V{v+116}',e,(start+end)//2,mid-12)
    for n in nodes.values():
        x,y=n['pos']
        focus=n['tag'] in ('POLICY','RESULT','COMPLETED')
        svg+=rect(x,y,*n['size'],'#f5e7e2' if focus else '#fff',ACCENT if focus else MUTED,8)
        svg+=text(x+20,y+28,n['tag'],'tag hot' if focus else 'tag')
        svg+=text(x+20,y+64,n['label'])+text(x+20,y+92,n['sublabel'],'meta')
    return svg


def sequence(nodes,edges):
    svg=''
    xs={key:128+256*i for i,key in enumerate(nodes)}
    for key,n in nodes.items():
        x=xs[key]
        svg+=rect(x-108,52,216,80,'#fff',MUTED,6)
        svg+=text(x,84,n['label'],'','middle')+text(x,110,n['sublabel'],'meta','middle')
        svg+=f'<path d="M{x} 132 V640" stroke="{MUTED}" stroke-dasharray="4 5"/>'
    for i,e in enumerate(edges):
        x,u=xs[e['from']],xs[e['to']]
        y=188+i*(432//(len(edges)-1))
        svg+=arrow(f'M{x} {y} H{u}',e,(x+u)//2,y-12)
    return svg


def schema(nodes):
    svg=''
    for n in nodes.values():
        x,y=40+n['col']*408,48+n['row']*268
        svg+=rect(x,y,384,56+22*len(n['attributes']),'#fff',MUTED,6)
        svg+=rect(x+1,y+1,382,42,'#ececec')+text(x+16,y+28,n['label'])
        for i,a in enumerate(n['attributes']):
            y1=y+64+i*22
            suffix='?' if a['nullable'] else ''
            svg+=text(x+16,y1,a['name'],'field')
            svg+=text(x+280,y1,a['key'].upper(),'label hot','end')
            svg+=text(x+368,y1,a['type']+suffix,'meta','end')
    for i,s in enumerate(['Room v4','5 tables · 43 columns','No foreign keys','Schema export disabled']):
        svg+=text(920,392+i*48,s,'' if not i else 'meta')
    return svg


def render(f):
    d=json.loads(f.read_text(encoding='utf-8'))
    kind,meta=d['diagram_type'],d['meta']
    output=ROOT.parent/meta['output']
    assert output.parent==f.parent and output.suffix=='.html'
    nk,ek=LAYOUTS[kind]
    nodes={n['id']:n for n in d[nk]}
    edges=d[ek]
    assert len(nodes)==len(d[nk])<=9 and len(edges)<=12
    sources=sorted({s['path'] for n in nodes.values() for s in n['sources']})
    assert all((ROOT.parent/s).is_file() for s in sources)
    if kind=='erd':
        body=schema(nodes)
        legend='PK   Primary key       ?   Nullable column       Room maps Boolean to INTEGER'
    else:
        body=sequence(nodes,edges) if kind=='sequence' else network(nodes,edges)
        legend='Solid   Request or transfer        '
        if any(e['variant'] in ('optional','return') for e in edges):
            legend+='Dashed   Return or conditional path        '
        legend+='Orange   Key action'
    title,lead,slug=escape(meta['title']),escape(meta['description']),output.stem
    notes=''.join(f'<section><span class="num">0{i}</span><h2>{escape(c["title"])}</h2><p>{escape(c["items"][0])}</p></section>' for i,c in enumerate(d['cards'],1))
    refs=''.join(f'<a href="../../{s}">{Path(s).name}</a>' for s in sources)
    markers=''.join(f'<marker id="{m}" markerWidth="8" markerHeight="8" refX="8" refY="4" orient="auto"><path d="M0 0 L8 4 L0 8Z" fill="{color}"/></marker>' for m,color in [('arrow',MUTED),('focus',ACCENT)])
    html=f"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title} · Alpha</title><style>{CSS}</style></head>
<body><nav><a href="../index.html">Alpha / Design</a><span>Archify · {kind}</span><a href="../../.codebread/index.html">CodeBread ↗</a></nav>
<main><h1>{title}</h1><p>{lead}</p>
<figure tabindex="0" aria-label="Scrollable diagram">
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1280 720" role="img" aria-labelledby="{slug}-title {slug}-desc">
<title id="{slug}-title">{title}</title><desc id="{slug}-desc">{lead}</desc>
<defs>{markers}</defs>
{rect(0,0,1280,720)}{text(40,30,'ALPHA   /   '+kind.upper(),'tag')}{text(1240,30,meta['reviewed'],'tag','end')}
{body}
{rect(40,664,1200,1,'#bfc0c0')}{text(40,696,legend,'meta')}
</svg></figure>
<div class="notes">{notes}</div></main><footer>Sources {refs}</footer></body></html>
"""
    output.write_text(html,encoding='utf-8',newline='\n')


if __name__=='__main__':
    candidates=sorted(ROOT.glob('*/candidate.json'))
    assert len(candidates)==7
    for candidate in candidates:
        render(candidate)
