/* Run with the local Blockbench MCP in an empty Java Block/Item project named SVE-weapon-<id>.
 * sprite: a 16 x 16 array of original SVE ARGB pixel integers. The editable project embeds the sprite.
 * Greedy rectangles preserve its exact silhouette; shallow relief follows blade, rim and crystal regions.
 */
function authorSveWeapon({id, root, sprite, image}) {
    if (Project.name !== 'SVE-weapon-' + id || Format.id !== 'java_block') throw new Error('Wrong authoring project');
    if (Cube.all.length || Texture.all.length || sprite.length!==16 || sprite.some(r=>r.length!==16)) throw new Error('Bad source or project');
    Project.texture_width=Project.texture_height=16;
    const shield=id==='heavy_shield', wand=id==='diamond_wand', great=id==='monster_splitter';
    const hammer=id.endsWith('hammer'), dagger=id.endsWith('dagger');
    const points={
        diamond_wand:[[4.25,3.75,8],[14.5,14.5,8]],
        heavy_shield:[[8,7.4,8],[8,15.5,8]],
        monster_splitter:[[2.25,2.25,8],[15.5,15.5,8]],
        tempered_galaxy_dagger:[[3.2,2.9,8],[13.25,13.25,8]],
        tempered_galaxy_hammer:[[2.35,2.35,8],[13.2,13.2,8]],
        tempered_galaxy_sword:[[3.25,3.25,8],[15.5,15.5,8]]
    };
    const [grip,tip]=points[id];
    const texture=new Texture({name:id+'.png',id:'0',namespace:'stardewcraftsve',folder:'item/weapon'}).fromDataURL(image).add(false);
    const group=new Group({name:id,origin:grip}).init();
    const solid=(x,y)=>!!(sprite[y]?.[x]>>>24);
    function section(x,y) {
        if (!solid(x,y)) return 0;
        const span=x+15-y, diagonal=x+y-15;
        if(shield) {
            if(!solid(x-1,y)||!solid(x+1,y)||!solid(x,y-1)||!solid(x,y+1))return 5;
            return Math.abs(x-7.5)<2?3:2;
        }
        if(wand) return span>=21?5:span>=16?3:2;
        if(hammer)return span>=16?(Math.abs(diagonal)>=4?5:4):2;
        if(great)return span<6?2:span<=10?4:Math.abs(diagonal)<2?3:1;
        const guard=dagger?12:9;
        if(span<guard-2)return 2;
        if(span<=guard+1)return 4;
        return Math.abs(diagonal)<1.1?2:1;
    }
    const depths=[0,.72,.94,1.1,1.24,1.42];
    const heights=sprite.map((row,y)=>row.map((_,x)=>section(x,y)));
    const used=sprite.map(row=>row.map(()=>false));
    let count=0;
    for(let y=0;y<16;y++)for(let x=0;x<16;x++) {
        const tier=heights[y][x];
        if(!tier||used[y][x])continue;
        let w=1,h=1;
        while(x+w<16&&!used[y][x+w]&&heights[y][x+w]===tier)w++;
        while(y+h<16&&heights[y+h].slice(x,x+w).every((v,k)=>v===tier&&!used[y+h][x+k]))h++;
        for(let j=y;j<y+h;j++)for(let i=x;i<x+w;i++)used[j][i]=true;
        const depth=depths[tier], from=[x,16-y-h,8-depth/2], to=[x+w,16-y,8+depth/2];
        const uv={
            south:[x,y,x+w,y+h],north:[x+w,y,x,y+h],
            up:[x,y,x+w,y+1],down:[x,y+h-1,x+w,y+h],
            west:[x,y,x+1,y+h],east:[x+w-1,y,x+w,y+h]
        };
        const cube=new Cube({name:'pixel_relief_'+(++count),from,to,origin:grip,autouv:0}).init().addTo(group);
        for(const [face,area] of Object.entries(uv)){
            cube.faces[face].uv=area;
            cube.faces[face].texture=texture.uuid;
        }
    }
    Canvas.updateAll();
    const model=Codecs.java_block.compile({raw:true});
    model.credit='SVE / Blockbench - original pixel silhouette, shallow relief';
    model.texture_size=[16,16];
    model.textures={'0':'stardewcraftsve:item/weapon/'+id,particle:'stardewcraftsve:item/weapon/'+id};
    model.gui_light='front';
    model.display={
        thirdperson_righthand:{rotation:[0,-90,55],translation:[0,4,.5],scale:[.85,.85,.85]},
        thirdperson_lefthand:{rotation:[0,90,-55],translation:[0,4,.5],scale:[.85,.85,.85]},
        firstperson_righthand:{rotation:[0,-90,25],translation:[1.13,3.2,1.13],scale:[.68,.68,.68]},
        firstperson_lefthand:{rotation:[0,90,-25],translation:[-1.13,3.2,1.13],scale:[.68,.68,.68]},
        ground:{rotation:[0,0,0],translation:[0,2,0],scale:[.5,.5,.5]},
        fixed:{rotation:[0,180,0],translation:[0,0,0],scale:[1,1,1]}
    };
    for(const [key,slot] of Object.entries(model.display))Project.display_settings[key]=new DisplaySlot(key).extend(slot);
    const assets=root+'/src/main/resources/assets/stardewcraftsve';
    function write(path,content){Blockbench.writeFile(path,{content,savetype:'text'});}
    write(assets+'/models/item/weapon_3d/'+id+'.json',JSON.stringify(model,null,2)+'\n');
    const wrapper={loader:'neoforge:separate_transforms',base:{parent:'stardewcraftsve:item/weapon_3d/'+id},perspectives:{gui:{parent:'minecraft:item/generated',textures:{layer0:'stardewcraftsve:item/weapon/'+id}}}};
    write(assets+'/models/item/'+id+'.json',JSON.stringify(wrapper,null,2)+'\n');
    const project=Codecs.project.compile({absolute_paths:false,bitmaps:true,raw:true});
    for(const t of project.textures||[]){delete t.path;delete t.relative_path;}
    write(root+'/build/previews/weapons/'+id+'.bbmodel',JSON.stringify(project));
    const anchor={grip:grip.map(v=>(v-8)/16),tip:tip.map(v=>(v-8)/16)};
    authorSveWeaponMotion({id,root,anchor});
    return {id,uuid:Project.uuid,cubes:Cube.all.length,grip:anchor.grip,tip:anchor.tip};
}

function authorSveWeaponMotion({id,root,anchor}) {
    const shield=id==='heavy_shield', dagger=id.endsWith('dagger'), hammer=id.endsWith('hammer');
    const great=id==='monster_splitter', wand=id==='diamond_wand', heavy=great||hammer;
    const rest={palm:[.5,heavy?-.57:-.52,-.72],tip:[.36,heavy?.22:.06,-1.02],edge:[-.25,-.35,-1]};
    if(dagger){rest.palm=[.5,-.50,-.7];rest.tip=[.32,.06,-1.1];rest.edge=[-.3,-.3,-1];}
    if(wand){rest.palm=[.51,-.53,-.71];rest.tip=[.34,.14,-1.1];rest.edge=[-.35,-.4,-1];}
    if(shield){rest.palm=[.61,-.79,-.74];rest.tip=[.66,.15,-.87];rest.edge=[.82,.1,.5];}
    if(hammer){rest.palm=[.54,-.54,-.75];rest.tip=[.54,.26,-1.17];rest.edge=[-.86,.07,.36];}
    if(great){rest.palm=[.5,-.55,-.8];rest.tip=[.41,.22,-1.28];rest.edge=[-.35,-.25,-.92];}
    function key(t,palm,tip,edge=rest.edge){return {t:Math.round(t),palm,tip,edge};}
    function idle(t){return key(t,rest.palm,rest.tip,rest.edge);}
    function clip(name,kind,length,contact) {
        let rows;
        if(kind==='bash')rows=[idle(0),key(contact*.55,[.62,-.68,-.59],[.68,.24,-.66],[.9,0,.4]),
            key(contact,[.14,-.42,-1.16],[.1,.5,-1.21],[1,0,0]),
            key(contact+90,[.22,-.54,-1.01],[.18,.42,-1.09],[1,0,0]),idle(length)];
        else if(kind==='jab')rows=[idle(0),key(contact*.5,[.48,-.44,-.52],[.35,-.02,-.92]),
            key(contact,[.23,-.26,-1.05],[.12,-.12,-1.9],[-1,0,0]),
            key(contact+45,[.25,-.3,-.98],[.18,-.15,-1.75],[-1,0,0]),idle(length)];
        else if(kind==='chop')rows=[idle(0),key(contact*.55,[.56,-.15,-.83],[.37,.9,-.65],[-1,0,0]),
            key(contact,[.27,-.33,-.97],[.12,-.5,-1.75],[-1,-.1,0]),
            key(contact+65,[.18,-.65,-.81],[-.2,-1.08,-1.25],[-1,-.15,.1]),
            key(length*.7,[.28,-.6,-.66],[.1,-.1,-1.22]),idle(length)];
        else if(kind==='rise')rows=[idle(0),key(contact*.5,[.15,-.58,-.59],[-.76,-.6,-.69],[-.3,1,.2]),
            key(contact,[.3,-.32,-.97],[.16,.11,-1.61],[-.7,-.45,.15]),
            key(contact+55,[.62,-.12,-.59],[1.03,.58,-.62],[-.7,.1,-.5]),
            key(length*.72,[.6,-.27,-.62],[.82,.37,-.8]),idle(length)];
        else rows=[idle(0),key(contact*.5,[.64,-.1,-.51],[1.04,.6,-.55],[-.7,.5,-.2]),
            key(contact,[.29,-.28,-.98],[-.16,.04,-1.58],[-.8,-.5,.2]),
            key(contact+55,[-.04,-.51,-.7],[-.98,-.48,-.92],[-.4,.8,.3]),
            key(length*.7,[.22,-.53,-.69],[-.3,-.16,-1.14]),idle(length)];
        return {name,length,contact,cut:[Math.round(contact*.55),contact+65],
            hitstop:[heavy?45:22,heavy?65:35],keys:rows};
    }
    const length=great?940:hammer?680:shield?530:dagger?285:wand?330:470;
    const contact=heavy?125:shield?90:dagger?65:wand?70:85;
    const kinds=shield?['bash']:dagger?['jab','rise','cut']:heavy?['chop','cut']:['cut','rise','chop'];
    const clips=kinds.map((kind,i)=>clip('attack_'+(i+1),kind,length,contact));
    const skills=[];
    if(shield)skills.push({name:'block',length:200,contact:0,cut:[0,0],keys:[idle(0),key(200,[.21,-.66,-.84],[.21,.29,-.92],[1,0,0])]});
    if(shield){
        const brace=t=>key(t,[.18,-.58,-.95],[.18,.36,-1.03],[1,0,0]);
        skills.push({name:'stardewcraftsve:heavy_guard',length:600,contact:0,cut:[0,0],
            keys:[idle(0),brace(65),brace(490),idle(600)]});
        skills.push(clip('stardewcraftsve:bulwark_bash','bash',800,250));
    }
    if(wand){
        const exile=clip('stardewcraftsve:crystal_banishment','jab',600,200);
        exile.keys.splice(1,1,key(75,[.57,-.36,-.55],[.52,.36,-.89],[-.48,-.1,-.96]),
            key(152,[.41,-.31,-.75],[.28,.21,-1.28],[-.62,-.1,-.6]));
        const pulse=clip('stardewcraftsve:prismatic_pulse','rise',1000,350);
        pulse.keys=[idle(0),key(120,[.58,-.45,-.58],[.72,.1,-.78]),
            key(245,[.32,-.16,-.8],[.17,.74,-1.08],[-.64,-.1,-.68]),
            key(350,[.21,-.32,-1.04],[.13,.24,-1.58],[-.9,0,-.1]),
            key(470,[.32,-.38,-.88],[.08,.33,-1.35],[-.9,0,-.2]),
            key(720,[.58,-.3,-.67],[.51,.31,-1.08]),idle(1000)];
        skills.push(exile,pulse);
    }
    if(great){
        const cleave=clip('stardewcraftsve:sundering_cleave','cut',1200,450);
        cleave.keys=[idle(0),key(180,[.71,-.33,-.53],[1.18,.27,-.36],[-.51,-.12,-.83]),
            key(355,[.72,-.22,-.5],[1.35,.18,-.29],[-.19,-.52,-.79]),
            key(450,[.28,-.28,-1.04],[.11,-.05,-1.79],[-.91,-.34,0]),
            key(516,[-.04,-.46,-.74],[-1.12,-.5,-.91],[-.13,-.57,.82]),
            key(665,[.03,-.46,-.71],[-.94,-.53,-1.05],[-.24,-.55,.79]),
            key(895,[.33,-.51,-.8],[.06,.01,-1.36]),idle(1200)];
        cleave.cut=[355,540];
        const quake=clip('stardewcraftsve:earthsplitter','chop',1600,700);
        quake.keys=[idle(0),key(240,[.64,-.25,-.86],[.64,.67,-1.04],[-.7,-.1,-.7]),
            key(480,[.72,.04,-.87],[.86,.97,-.8],[-1,0,0]),
            key(610,[.63,.07,-.92],[.64,.99,-.93],[-1,0,0]),
            key(700,[.24,-.43,-1.03],[.05,-.81,-1.86],[-1,0,0]),
            key(793,[.21,-.67,-.9],[.15,-1.41,-1.57],[-1,0,0]),
            key(1010,[.26,-.66,-.91],[.14,-1.15,-1.62],[-1,0,0]),
            key(1300,[.41,-.52,-.82],[.27,-.07,-1.45]),idle(1600)];
        quake.cut=[605,796];
        skills.push(cleave,quake);
    }
    if(id==='tempered_galaxy_sword') {
        skills.push(clip('startrail_rift','jab',400,65));
        skills.push(clip('galaxy_judgement','chop',600,80));
    }
    if(dagger) {
        const stab=clip('galaxy_dagger_starstab','jab',395,60);
        stab.keys=[idle(0)];
        const strikes=[60,160,260];
        for(const t of strikes){
            stab.keys.push(key(t-35,[.46,-.4,-.62],[.25,-.04,-1.12]));
            stab.keys.push(key(t,[.22,-.24,-1.04],[.1,-.1,-1.95],[-1,0,0]));
            stab.keys.push(key(t+35,[.33,-.32,-.8],[.23,-.04,-1.3]));
        }
        stab.keys.push(idle(395));stab.cut=[25,295];
        stab.strikes=strikes.map(t=>({contact:t,cut:[t-35,t+35],hitstop:10}));
        skills.push(stab,{...structuredClone(stab),name:'galaxy_dagger_ready'});
        skills.push(clip('galaxy_dagger_starleap','jab',400,65));
    }
    if(hammer){
        skills.push(clip('galaxy_hammer_starshock_sweep','cut',600,250));
        skills.push(clip('galaxy_hammer_starfall_quake','chop',800,350));
    }
    const data={
        presentation:{grip:anchor.grip,tip:anchor.tip,color:wand?'#8be7ff':shield?'#c9c4d2':great?'#d6c7ad':'#bf80ff',
            two_handed:heavy,kind:shield?'shield':dagger?'dagger':hammer?'hammer':great?'greatsword':wand?'wand':'sword'},
        rig:{shoulder:[.62,-.78,-.22],arm_length:.625,item_scale:shield?.95:great?1.22:dagger?.76:hammer?1.08:wand?.88:.91,grip:.2},
        rest,combo_reset_ms:great?5300:hammer?1700:1100,blend_ms:40,clips,skills};
    Blockbench.writeFile(root+'/src/main/resources/assets/stardewcraftsve/weapon_motion/'+id+'.json',
        {content:JSON.stringify(data,null,2)+'\n',savetype:'text'});
}
