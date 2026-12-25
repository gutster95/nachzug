# Converts design/pieces/*.svg to Android vector drawables and creates the app icon
import pathlib,re
import xml.etree.ElementTree as ET
root=pathlib.Path(__file__).resolve().parents[2];res=root/'android/app/src/main/res'
NS='xmlns:android="http://schemas.android.com/apk/res/android"'
def hexc(c):return '#'+''.join(x*2 for x in c[1:]) if len(c)==4 else c
def paths(svg):
    out=[]
    def walk(e,st):
        st={**st,**{k:v for k,v in e.attrib.items() if k.startswith(('fill','stroke'))}}
        t=e.tag.split('}')[1];d=None
        if t=='path':d=e.get('d')
        if t=='circle':x,y,r=(float(e.get(k)) for k in('cx','cy','r'));d=f'M{x-r} {y}a{r} {r} 0 1 1 {2*r} 0a{r} {r} 0 1 1 {-2*r} 0z'
        if d:
            a=[f'android:pathData="{d}"'];f=st.get('fill','#000');s=st.get('stroke','none')
            if f!='none':a.append(f'android:fillColor="{hexc(f)}"')
            if st.get('fill-rule')=='evenodd':a.append('android:fillType="evenOdd"')
            if s!='none':a+= [f'android:strokeColor="{hexc(s)}"',f'android:strokeWidth="{st.get("stroke-width","1")}"',f'android:strokeLineCap="{st.get("stroke-linecap","butt")}"',f'android:strokeLineJoin="{st.get("stroke-linejoin","miter")}"']
            out.append('<path '+' '.join(a)+'/>')
        for c in e:walk(c,st)
    walk(ET.parse(svg).getroot(),{});return '\n'.join(out)
for f in sorted((root/'design/pieces').glob('*.svg')):
    (res/'drawable'/f'{f.stem[0]}_{f.stem[1].lower()}.xml').write_text(f'<vector {NS} android:width="45dp" android:height="45dp" android:viewportWidth="45" android:viewportHeight="45">\n{paths(f)}\n</vector>\n')
(res/'drawable/ic_launcher_fg.xml').write_text(f'<vector {NS} android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n<group android:scaleX="1.4" android:scaleY="1.4" android:translateX="22.5" android:translateY="21">\n{paths(root/"design/pieces/wN.svg")}\n</group>\n</vector>\n')
(res/'mipmap-anydpi-v26/ic_launcher.xml').write_text(f'<adaptive-icon {NS}>\n<background android:drawable="@color/launcher"/>\n<foreground android:drawable="@drawable/ic_launcher_fg"/>\n</adaptive-icon>\n')
