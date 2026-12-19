"""Writes a fictional demo playlist (demo.m3u), guide (demo.xml) and logos for README screenshots.
Usage: python make_demo_data.py <out-dir> <host:port>   then: python -m http.server <port> --directory <out-dir>"""
import random, datetime, os
from PIL import Image, ImageDraw, ImageFont
import sys
site=sys.argv[1]  # output folder, e.g. demo-site
font=os.path.join(os.path.dirname(__file__),"..","..","assets","Outfit.ttf")
IP=sys.argv[2]  # host:port the TV can reach, e.g. 192.168.1.100:8099
ch=[ # id,name,group,color,glyph
("northwire","Northwire News","News","#1f6feb","N"),("meridian","Meridian 24","News","#d73a49","M"),("worldbrief","World Brief","News","#6f42c1","W"),
("arena1","Arena One","Sports","#238636","A"),("fastlane","Fastlane Racing","Sports","#e36209","F"),("courtside","Courtside","Sports","#bf3989","C"),
("cinemaone","Cinema One","Movies","#8957e5","C"),("noirclassics","Noir Classics","Movies","#6e7681","N"),("matinee","Matinee","Movies","#d29922","M"),
("harborbay","Harbor Bay","Series","#0e8a7d","H"),("longform","Longform","Series","#3fb950","L"),("thirdact","Third Act","Series","#f85149","3"),
("prism","Prism","Entertainment","#a371f7","P"),("sundial","Sundial","Entertainment","#db6d28","S"),("openhouse","Open House","Entertainment","#2f81f7","O"),
("giggle","Giggle Box","Comedy","#e3b341","G"),("standup","Standup Room","Comedy","#ec6cb9","S"),
("hifi","Hi-Fi Radio TV","Music","#58a6ff","H"),("vinyl","Vinyl Hour","Music","#7ee787","V"),("encore","Encore","Music","#ff7b72","E"),
("kitekids","Kite Kids","Kids","#39c5cf","K"),("bubblepop","Bubblepop","Kids","#f778ba","B"),("tinytown","Tiny Town","Kids","#56d364","T"),
("wildplanet","Wild Planet","Documentary","#2ea043","W"),("deepblue","Deep Blue","Documentary","#1f6feb","D"),("pastlives","Past Lives","Documentary","#9e6a03","P"),
("serenity","Serenity","Religious","#8b949e","S"),("lightpath","Lightpath","Religious","#d4a72c","L"),
]
os.makedirs(site+"/logos",exist_ok=True)
f=ImageFont.truetype(font,150)
for i,n,g,c,gl in ch:
    im=Image.new("RGBA",(256,256),(0,0,0,0)); d=ImageDraw.Draw(im)
    d.rounded_rectangle((16,16,240,240),50,fill=c)
    w=d.textlength(gl,font=f); d.text((128-w/2,128),gl,font=f,fill="white",anchor="lm")
    im.save(f"{site}/logos/{i}.png")
with open(f"{site}/demo.m3u","w",encoding="utf-8") as o:
    o.write("#EXTM3U\n")
    for i,n,g,c,gl in ch:
        o.write(f'#EXTINF:-1 tvg-id="{i}" tvg-name="{n}" tvg-logo="http://{IP}/logos/{i}.png" group-title="{g}",{n}\nhttp://{IP}/stream/{i}.m3u8\n')
shows={"News":["Morning Briefing","Top Stories","The Midday Report","World Tonight","Business Hour","Late Edition"],
"Sports":["Match Day Live","Highlights Reel","The Sports Desk","Classic Replay","Pit Lane","Courtside Weekly"],
"Movies":["The Last Lighthouse","Paper Cities","Midnight Express Line","A Quiet Harbor","Seven Windows","Golden Hour"],
"Series":["Harbor Bay","The Long Way Round","Third Act","Signal Fires","Small Hours","Quarter Past"],
"Entertainment":["The Big Quiz","Open House","Weekend Showcase","Talent Night","Home Makeover","The Panel"],
"Comedy":["Giggle Hour","Standup Room Live","Sketch Club","Punchline","Late Laughs","Improv Night"],
"Music":["Top 20 Countdown","Unplugged","Vinyl Hour","Live Sessions","New Releases","Encore"],
"Kids":["Kite Club","Bubblepop Adventures","Tiny Town Tales","Cartoon Block","Story Time","Puzzle Pals"],
"Documentary":["Wild Planet","Deep Blue","Past Lives","How It's Built","Edge of the World","Night Sky"],
"Religious":["Morning Reflection","Evening Prayer","Sacred Music","Daily Wisdom","Stillness","Sunday Service"]}
now=datetime.datetime.now(datetime.timezone.utc).replace(minute=0,second=0,microsecond=0)
start=now-datetime.timedelta(hours=4)
def t(d): return d.strftime("%Y%m%d%H%M%S +0000")
random.seed(7)
with open(f"{site}/demo.xml","w",encoding="utf-8") as o:
    o.write('<?xml version="1.0" encoding="UTF-8"?>\n<tv generator-info-name="lumen-demo">\n')
    for i,n,g,c,gl in ch: o.write(f'<channel id="{i}"><display-name>{n}</display-name></channel>\n')
    for i,n,g,c,gl in ch:
        cur=start; k=random.randrange(6)
        while cur<now+datetime.timedelta(hours=40):
            dur=random.choice([30,60,60,90,120]); end=cur+datetime.timedelta(minutes=dur)
            title=shows[g][k%6]; k+=1
            o.write(f'<programme start="{t(cur)}" stop="{t(end)}" channel="{i}"><title>{title}</title><desc>Demo programme.</desc></programme>\n'); cur=end
    o.write("</tv>\n")
print("ok",len(ch))
