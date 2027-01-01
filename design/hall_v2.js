const fs=require("fs"),zlib=require("zlib"),path=require("path");
const out=path.join(__dirname,"..","src","main","resources","data","hrrmcraft","structure","hall_v2.nbt");
function u(s){let b=Buffer.from(s),len=Buffer.alloc(2);len.writeUInt16BE(b.length);return Buffer.concat([len,b]);}
function i(n){let b=Buffer.alloc(4);b.writeInt32BE(n);return b;}
function tag(t,n,v){return Buffer.concat([Buffer.from([t]),u(n),v]);}
function vec(v){return Buffer.concat([Buffer.from([3]),i(3),...v.map(i)]);}
function objs(n,v){return tag(9,n,Buffer.concat([Buffer.from([10]),i(v.length),...v]));}
const END=Buffer.from([0]),blocks=new Map();
function put(x,y,z,name,props={}){blocks.set([x,y,z].join(","),{name,props});}
const w=7;
for(let x=0;x<w;x++)for(let z=0;z<5;z++){
  let edge=x===0||x===6||z===0||z===4;if(!edge)continue;
  const corner=(x===0||x===6)&&(z===0||z===4);
  for(let y=0;y<4;y++){
    if(x===3&&z===0&&y<3)continue;
    let framing=corner||z===0&&(x===2||x===4);
    let window=(z===0||z===4)?(x===1||x===5):(z===1||z===3);
    if(framing)put(x,y,z,y===0?"stone_bricks":"stripped_oak_log");
    else if(y===0||y===3)put(x,y,z,"stone_bricks");
    else if(window)put(x,y,z,"glass");
    else put(x,y,z,"oak_planks");
  }
}
for(let z=0;z<5;z++){
  for(let x=1;x<6;x++)if(z===0||z===4||z===2)put(x,3,z,"stripped_oak_log",{axis:"x"});
  put(0,4,z,"deepslate_tile_stairs",{facing:"east",half:"bottom"});
  put(6,4,z,"deepslate_tile_stairs",{facing:"west",half:"bottom"});
  put(1,4,z,"oak_planks");put(5,4,z,"oak_planks");
  put(1,5,z,"deepslate_tile_stairs",{facing:"east",half:"bottom"});
  put(5,5,z,"deepslate_tile_stairs",{facing:"west",half:"bottom"});
  put(2,5,z,"oak_planks");put(4,5,z,"oak_planks");
  put(2,6,z,"deepslate_tile_stairs",{facing:"east",half:"bottom"});
  put(4,6,z,"deepslate_tile_stairs",{facing:"west",half:"bottom"});
  put(3,6,z,"deepslate_tile_slab",{type:"top"});
  if(z===0||z===4){put(2,4,z,"oak_planks");put(3,4,z,"stripped_oak_log");put(4,4,z,"oak_planks");put(3,5,z,"glass");}
}
// Entrance remains a three-block-high, one-block-wide arch, and its first two cells remain unobstructed.
put(3,3,0,"stone_bricks");
put(1,0,3,"bookshelf");put(5,0,3,"bookshelf");put(3,0,3,"lectern",{facing:"north"});
put(1,0,1,"lantern");put(5,0,1,"lantern");put(3,0,2,"red_carpet");
const ids=[],palette=new Map();
for(const e of blocks.values()){let k=JSON.stringify(e);if(!palette.has(k)){palette.set(k,palette.size);ids.push(e);}}
const entries=ids.map(e=>{let b=[tag(8,"Name",u("minecraft:"+e.name))];if(Object.keys(e.props).length)b.push(tag(10,"Properties",Buffer.concat([...Object.entries(e.props).map(([k,v])=>tag(8,k,u(v))),END])));return Buffer.concat([...b,END]);});
const data=[...blocks.entries()].map(([key,v])=>({pos:key.split(",").map(Number),state:palette.get(JSON.stringify(v))})).sort((a,b)=>a.pos[1]-b.pos[1]||a.pos[2]-b.pos[2]||a.pos[0]-b.pos[0]).map(b=>Buffer.concat([tag(9,"pos",vec(b.pos)),tag(3,"state",i(b.state)),END]));
let raw=tag(10,"",Buffer.concat([tag(3,"DataVersion",i(4671)),tag(9,"size",vec([7,7,5])),objs("palette",entries),objs("blocks",data),objs("entities",[]),END]));
fs.writeFileSync(out,zlib.gzipSync(raw,{mtime:0}));console.log("New hall blueprint:",blocks.size,"blocks",out);
