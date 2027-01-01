const fs=require("fs"),zlib=require("zlib"),path=require("path");
const out=path.join(__dirname,"..","src","main","resources","data","hrrmcraft","structure","hall_v4.nbt");
function u(s){let b=Buffer.from(s),len=Buffer.alloc(2);len.writeUInt16BE(b.length);return Buffer.concat([len,b]);}
function i(n){let b=Buffer.alloc(4);b.writeInt32BE(n);return b;}
function tag(t,n,v){return Buffer.concat([Buffer.from([t]),u(n),v]);}
function vec(v){return Buffer.concat([Buffer.from([3]),i(3),...v.map(i)]);}
function objs(n,v){return tag(9,n,Buffer.concat([Buffer.from([10]),i(v.length),...v]));}
const END=Buffer.from([0]),blocks=new Map();
function put(x,y,z,name,props={}){blocks.set([x,y,z].join(","),{name,props});}
// Original compact 9 x 7 civic cottage: stone base, log frame, wooden gable and covered porch.
const w=9,depth=7;
for(let x=1;x<=7;x++)for(let z=1;z<=5;z++){
  if(x!==1&&x!==7&&z!==1&&z!==5)continue;
  const corner=(x===1||x===7)&&(z===1||z===5);
  for(let y=0;y<4;y++){
    if(x===4&&z===1&&y<3)continue;
    const window=(z===1||z===5)?(x===2||x===6):(z===2||z===4);
    if(y===0)put(x,y,z,"stone_bricks");
    else if(corner||z===1&&(x===3||x===5))put(x,y,z,"spruce_log");
    else if(window&&y<3)put(x,y,z,"glass");
    else put(x,y,z,"oak_planks");
  }
}
// Porch uprights and low rails: completely open central approach.
for(const x of [1,7]){
  put(x,0,0,"stone_bricks");for(let y=1;y<=3;y++)put(x,y,0,"spruce_log");
}
for(const x of [2,6]){put(x,0,0,"stone_bricks");put(x,1,0,"spruce_fence");put(x,2,0,"lantern");}
for(let z=0;z<depth;z++){
  for(let x=0;x<w;x++){
    let d=Math.min(x,w-1-x);
    if(d===4){put(x,8,z,"spruce_slab",{type:"bottom"});put(x,7,z,"spruce_planks");continue;}
    const y=4+d;
    put(x,y,z,"spruce_stairs",{facing:x<4?"east":"west",half:"bottom"});
    if(d>0)put(x,y-1,z,"spruce_planks");
    if((z===1||z===5)&&d>1)for(let k=4;k<y-1;k++)put(x,k,z,"oak_planks");
  }
}
// Front and back eaves with one visible horizontal beam.
for(const z of [1,5])for(let x=2;x<=6;x++)put(x,3,z,"spruce_log",{axis:"x"});
// Tall narrow glass windows close both gable openings.
for(const z of [1,5])for(let y=4;y<=6;y++)put(4,y,z,"glass");
// Single brick chimney, modest rather than oversized.
for(let y=4;y<=10;y++)put(6,y,4,"bricks");
// Actual civic interior: books and records, clerk desk, mayor chair, lectern, storage.
put(2,0,4,"chest",{facing:"north"});
put(6,0,4,"bookshelf");put(6,1,4,"bookshelf");
for(const x of [3,4,5])put(x,0,3,"spruce_slab",{type:"top"});
put(4,0,4,"spruce_stairs",{facing:"north",half:"bottom"});
put(6,0,2,"lectern",{facing:"west"});
put(2,0,2,"lantern");put(3,1,3,"lantern");
put(4,0,2,"red_carpet");
const ids=[],palette=new Map();
for(const e of blocks.values()){let k=JSON.stringify(e);if(!palette.has(k)){palette.set(k,palette.size);ids.push(e);}}
const entries=ids.map(e=>{let b=[tag(8,"Name",u("minecraft:"+e.name))];if(Object.keys(e.props).length)b.push(tag(10,"Properties",Buffer.concat([...Object.entries(e.props).map(([k,v])=>tag(8,k,u(v))),END])));return Buffer.concat([...b,END]);});
const data=[...blocks.entries()].map(([key,v])=>({pos:key.split(",").map(Number),state:palette.get(JSON.stringify(v))})).sort((a,b)=>a.pos[1]-b.pos[1]||a.pos[2]-b.pos[2]||a.pos[0]-b.pos[0]).map(b=>Buffer.concat([tag(9,"pos",vec(b.pos)),tag(3,"state",i(b.state)),END]));
let raw=tag(10,"",Buffer.concat([tag(3,"DataVersion",i(4671)),tag(9,"size",vec([9,11,7])),objs("palette",entries),objs("blocks",data),objs("entities",[]),END]));
fs.writeFileSync(out,zlib.gzipSync(raw,{mtime:0}));console.log("New hall blueprint:",blocks.size,"blocks",out);
