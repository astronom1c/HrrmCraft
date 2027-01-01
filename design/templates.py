"""Write editable, single-palette Java structure templates without dependencies."""
from pathlib import Path
import struct,gzip
out=Path(__file__).resolve().parents[1]/'src/main/resources/data/hrrmcraft/structure'
out.mkdir(parents=True,exist_ok=True)
def u(s):return struct.pack('>H',len(s.encode()))+s.encode()
def i(x):return struct.pack('>i',x)
def vec(x):return bytes([3])+i(3)+b''.join(map(i,x))
def tag(t,n,v):return bytes([t])+u(n)+v
def objs(n,values):return tag(9,n,bytes([10])+i(len(values))+b''.join(values))
def write(name,w,blocks):
    names=list(dict.fromkeys(blocks.values()))
    palette=objs('palette',[tag(8,'Name',u('minecraft:'+n))+b'\0' for n in names])
    data=objs('blocks',[tag(9,'pos',vec(p))+tag(3,'state',i(names.index(b)))+b'\0' for p,b in sorted(blocks.items(),key=lambda e:e[0][1])])
    root=tag(3,'DataVersion',i(4671))+tag(9,'size',vec([32,10,32] if name=='test' else [w,max(p[1] for p in blocks)+1,5]))+palette+data+objs('entities',[])+b'\0'
    folder=out if name!='test' else Path(__file__).resolve().parents[1]/'src/qa/resources/data/hrrmcraft/structure'
    folder.mkdir(parents=True,exist_ok=True)
    (folder/(name+'.nbt')).write_bytes(gzip.compress(tag(10,'',root),mtime=0))
for k,name in enumerate('home lodge hall market store farm workshop smithy yard bakery inn school clinic post plaza pavilion walk bridge lamp park tower wall gate'.split()):
    w=7 if k in (1,2,10,11,20,21,22) else 5
    b={}
    def put(x,y,z,m='oak_planks'): b[x,y,z]=m
    mid=w//2
    if k<14:
        high=4 if k in (1,2,7,10) else 3
        for x in range(w):
            for z in range(5):
                corner=x in (0,w-1) and z in (0,4)
                edge=x in (0,w-1) or z in (0,4)
                if edge and (corner or k not in (3,5,8)):
                    for y in range(high):
                        if z==0 and x==mid and y<2:continue
                        if not corner and y==1 and (x==mid or z==2):put(x,y,z,'oak_fence')
                        else:put(x,y,z,'stripped_oak_log' if corner else 'oak_planks')
                if k in (3,5,8) and z==3:put(x,0,z,'oak_slab')
                put(x,high,z,'oak_slab' if x in (0,w-1) else 'oak_planks')
                if k not in (3,5,8) and abs(x-mid)<=int(w==7):put(x,high+1,z,'oak_slab')
        put(w-2,0,3,['composter','crafting_table','crafting_table','composter','chest','composter','crafting_table','crafting_table','chest','composter','chest','crafting_table','chest','crafting_table'][k])
        if k in (2,13):put(w-2,0,0,'oak_planks')
    elif k in (14,19):
        for x in [0,4]:
            for z in range(1,4):put(x,0,z,'oak_slab')
        if k==19:
            for z in range(1,4):put(2,0,z,'oak_slab')
    elif k in (15,20):
        h=6 if k==20 else 3
        for x in range(w):
            for z in range(5):
                if x in (0,w-1) and z in (0,4):
                    for y in range(h):put(x,y,z,'stripped_oak_log')
                put(x,h,z,'oak_slab')
                if k==20 and (x in (0,w-1) or z in (0,4)):put(x,h+1,z,'oak_fence')
    elif k in (16,17):
        for z in range(5):
            for x in (1,2,3):put(x,0,z,'oak_slab')
            if k==17:
                for x in (0,4):put(x,0,z,'oak_fence')
    elif k==18:
        for y in range(3):put(2,y,2,'oak_fence')
        put(2,3,2,'oak_slab')
    else:
        for x in range(w):
            for y in range(4):
                if k==21 or abs(x-mid)>1 or y==3:put(x,y,2,'stripped_oak_log' if x%3==0 else 'oak_planks')
    write(name,w,b)
write('test',5,{(0,0,0):'grass_block'})
