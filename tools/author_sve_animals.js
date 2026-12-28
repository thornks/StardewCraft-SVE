/* Blockbench authoring recipe. Evaluate in the SVE project through MCP, then call
 * authorSveAnimal({variant, original, outputDirectory}). Runtime builds use the exports.
 * Units are Bedrock pixels. Each face gets a dedicated, padded atlas region.
 */
function authorSveAnimal({variant, original, outputDirectory}) {
    const camel = variant.includes('camel'), baby = variant.startsWith('baby_');
    const model = structuredClone(original);
    const geometry = model['minecraft:geometry'][0];
    const bones = new Map(geometry.bones.map(b => [b.name, b]));
    for (const b of bones.values()) b.cubes = [];
    const pieces = [];
    const adultPivots = camel ? {
        body:[0,20,0], hump:[0,29,-2], neck:[0,24,11], head:[0,35,20],
        eyes:[0,36.23,20], ear_left:[4,37,20], ear_right:[-4,37,20], tail:[0,23,-13]
    } : {
        body:[0,5,0], neck:[0,9.1,3.8], head:[0,13.8,5.1], eyes:[0,14.59,5.1],
        wing_left:[3.5,8.2,-1], wing_right:[-3.5,8.2,-1], tail:[0,7.3,-5.2],
        leg_left:[1.85,4.2,0], leg_right:[-1.85,4.2,0],
        foot_left:[1.85,.78,0], foot_right:[-1.85,.78,0]
    };
    if (camel) for (const end of ['front','back']) for (const side of ['left','right']) {
        const x=side==='left'?5.8:-5.8, z=end==='front'?9.5:-9.5;
        adultPivots['leg_'+end+'_'+side]=[x,19,z];
        adultPivots['knee_'+end+'_'+side]=[x,9,z];
        adultPivots['foot_'+end+'_'+side]=[x,1.65,z];
    }
    const headFamily = new Set(['head','jaw','eyes','ear_left','ear_right']);
    function factors(bone) {
        if (!baby) return [1,1,1];
        if (camel) return headFamily.has(bone)?[.84,.9,.77]
            :bone==='hump'?[.69,.48,.62]
            :bone.startsWith('leg_')?[.68,.49,.72]
            :bone.startsWith('knee_')?[.68,.47,.72]
            :bone.startsWith('foot_')?[.76,.82,.78]:[.74,.65,.7];
        return headFamily.has(bone)?[.9,.88,.92]:[.79,.68,.73];
    }
    function point(bone, p) {
        if (!baby) return p.slice();
        const anchor=headFamily.has(bone)?'head':bone;
        const old=adultPivots[anchor], next=bones.get(anchor).pivot, scale=factors(bone);
        return p.map((v,i)=>+(next[i]+(v-old[i])*scale[i]).toFixed(3));
    }
    function cube(bone, name, from, size, material, rotation, pivot, pattern) {
        const c={origin:point(bone,from),size:size.map((v,i)=>+(v*factors(bone)[i]).toFixed(3))};
        if (bone.startsWith('foot_')) {
            c.size[1]=+(c.size[1]+c.origin[1]).toFixed(3);
            c.origin[1]=0;
        }
        if (rotation) {c.rotation=rotation;c.pivot=point(bone,pivot||from.map((v,i)=>v+size[i]/2));}
        bones.get(bone).cubes.push(c);
        pieces.push({bone,name,c,material,pattern});
        return c;
    }
    const sides=[['left',1],['right',-1]];
    const jaw={name:'jaw', parent:'head', pivot:point('head',camel?[0,33.25,24.8]:[0,13.34,7.35]), cubes:[]};
    if (bones.has('jaw')) geometry.bones.splice(geometry.bones.indexOf(bones.get('jaw')),1);
    geometry.bones.push(jaw);
    bones.set('jaw',jaw);
    if (camel) for (const [side,sign] of sides) {
        bones.get('ear_'+side).pivot=point('head',[sign*3.05,37.4,19.55]);
    }
    if (camel) {
        cube('body','barrel',[-6.8,18,-11.8],[13.6,11.2,23.4],'fur');
        cube('body','breast',[-5.8,18.4,8.2],[11.6,10,5.3],'fur',[9,0,0],[0,23,10.6]);
        cube('body','belly',[-5.7,17.2,-9.6],[11.4,3.4,17.5],'belly');
        cube('body','rump',[-5.8,19.2,-13.1],[11.6,9.2,5],'fur',[-6,0,0],[0,23.8,-10.6]);
        cube('hump','ridge',[-3.05,28.2,-4.3],[6.1,7.8,4.8],'hump');
        cube('hump','slope_front',[-3.45,27.4,-.9],[6.9,5.5,9.2],'hump',[baby?-33:-41,0,0],[0,32.9,3.7]);
        cube('hump','slope_back',[-3.45,27.4,-9.8],[6.9,5.5,7.7],'hump',[baby?37:47,0,0],[0,32.9,-5.95]);
        cube('hump','slope_left',[1.4,27.5,-5.9],[4.15,6.6,8.3],'hump',[0,0,-25],[3.5,31,-1]);
        cube('hump','slope_right',[-5.55,27.5,-5.9],[4.15,6.6,8.3],'hump',[0,0,25],[-3.5,31,-1]);
        cube('neck','lower_neck',[-3.45,22.5,9],[6.9,10,6.7],'fur',[-24,0,0],[0,24,11]);
        cube('neck','upper_neck',[-2.8,28.3,13.05],[5.6,9,5.4],'fur',[-30,0,0],[0,31.1,15.7]);
        cube('neck','crest',[-1.28,29.8,12.2],[2.56,7.3,1.6],'mane',[-30,0,0],[0,31.1,15.7]);
        cube('neck','throat',[-2.4,24,12.5],[4.8,7.3,3.6],'belly',[-28,0,0],[0,26,14.3]);
        cube('head','skull',[-3.48,33,17.7],[6.96,5.65,6.1],'face');
        cube('head','brow',[-2.73,34.4,22.3],[5.46,3.3,4.8],'face',[-24,0,0],[0,36.2,23.2]);
        cube('head','muzzle',[-2.86,33.05,23.6],[5.72,2.95,6.3],'muzzle',null,null,'nostrils');
        cube('jaw','lower_lip',[-2.55,32.21,23.35],[5.1,1.12,6.3],'lip',null,null,'mouth');
        for (const [side,sign] of sides) {
            cube('head','cheek_'+side,[sign>0?2.1:-3.58,33.6,21.2],[1.48,1.98,3.35],'face');
            cube('head','eye_socket_'+side,[sign>0?2.6:-3.63,35.48,22.25],[1.03,1.76,1.85],'eyelid');
            cube('eyes','pupil_'+side,[sign>0?2.77:-3.73,35.8,22.99],[.96,1.05,1.22],'eye',null,null,'eye');
            cube('ear_'+side,'ear_'+side,[sign>0?2.55:-5.65,36.8,18.4],[3.1,1.52,2.23],'face',
                    [8,0,sign*-37],[sign*3.05,37.4,19.55]);
            cube('ear_'+side,'ear_inner_'+side,[sign>0?3.7:-5.28,37.1,20.53],[1.58,.95,.15],'ear',
                    [8,0,sign*-37],[sign*3.05,37.4,19.55]);
            for (const end of ['front','back']) {
                const z=end==='front'?9.5:-9.5, leg='leg_'+end+'_'+side, knee='knee_'+end+'_'+side, foot='foot_'+end+'_'+side;
                cube(leg,'upper_'+end+'_'+side,[sign*5.8-1.75,8.6,z-1.8],[3.5,11.7,3.6],'fur');
                cube(knee,'joint_'+end+'_'+side,[sign*5.8-1.5,7.45,z-1.65],[3,3.1,3.3],'joint');
                cube(knee,'shin_'+end+'_'+side,[sign*5.8-1.16,1.15,z-1.2],[2.32,7.5,2.4],'fur');
                cube(foot,'pad_'+end+'_'+side,[sign*5.8-1.92,0,z-1.8],[3.84,1.65,4.3],'pad',null,null,'toes');
            }
        }
        cube('tail','tail_base',[-.68,18.9,-13.84],[1.36,6.1,1.72],'fur',[-17,0,0],[0,23,-13]);
        cube('tail','tail_cord',[-.5,13.35,-14.74],[1,6.75,1.12],'fur');
        cube('tail','tail_brush',[-1.12,10.7,-15.28],[2.24,3.3,2.2],'tuft');
    } else {
        cube('body','body',[-3.65,3.2,-4.9],[7.3,6.1,9.3],'feather');
        cube('body','breast',[-3.05,3.75,3.55],[6.1,5.2,2.5],'feather',[8,0,0],[0,6.3,4.6]);
        cube('body','belly',[-3.08,2.8,-3.5],[6.16,2.4,7.3],'belly');
        cube('body','back',[-3.2,7.5,-4.8],[6.4,2,8.2],'feather',[-5,0,0],[0,8.3,0]);
        cube('neck','neck_base',[-1.6,8,3.05],[3.2,3.8,3.25],'feather',[-3,0,0],[0,9.1,3.8]);
        cube('neck','neck_column',[-1.33,10.35,3.8],[2.66,4.45,2.7],'feather',[-8,0,0],[0,12.2,5.1]);
        cube('head','head',[-2.05,13.05,3.7],[4.1,3.3,3.75],'feather');
        cube('head','forehead',[-1.85,14.25,6.15],[3.7,1.85,1.75],'feather',[9,0,0],[0,14.8,6.9]);
        cube('head','bill',[-1.55,13.28,7.3],[3.1,1,2.55],'bill',null,null,'bill');
        if (!baby) cube('head','knob',[-1.18,14.02,7.55],[2.36,.97,1.06],'bill',[-16,0,0]);
        cube('jaw','lower_bill',[-1.42,12.94,7.23],[2.84,.45,2.52],'bill_shadow');
        for (const [side,sign] of sides) {
            cube('head','eye_socket_'+side,[sign>0?1.61:-2.15,14.1,6.21],[.54,1.34,1.34],'eye_socket');
            cube('eyes','pupil_'+side,[sign>0?1.76:-2.22,14.33,6.75],[.46,.88,.86],'eye',null,null,'eye');
            cube('wing_'+side,'wing_upper_'+side,[sign>0?3.35:-4.35,5.15,-4.95],[1,3.8,7.6],'wing',
                    [-9,0,sign*4],[sign*3.5,8.2,-1], 'wing');
            cube('wing_'+side,'wing_tip_'+side,[sign>0?3.42:-4.28,4.73,-6.04],[.86,2.85,5.87],'wing_tip',
                    [-18,0,sign*3],[sign*3.5,7.4,-1], 'wing');
            cube('wing_'+side,'wing_covert_'+side,[sign>0?3.83:-4.55,6.7,-3.15],[.72,2.15,5.95],'feather',
                    [-14,0,sign*4],[sign*3.5,8.2,-1], 'wing');
            cube('leg_'+side,'leg_'+side,[sign*1.85-.46,.41,-.4],[.92,3.84,.93],'leg');
            cube('foot_'+side,'web_'+side,[sign*1.85-1.1,.04,-.7],[2.2,.58,3.05],'bill',null,null,'web');
            cube('foot_'+side,'toe_'+side,[sign*1.85-1.25,.04,1.45],[2.5,.42,1.16],'bill',null,null,'web');
        }
        cube('tail','tail_fan',[-2.9,5.95,-7.05],[5.8,1.75,3.2],'wing',[-21,0,0],[0,6.1,-5.3]);
        cube('tail','tail_tip',[-2.2,6.23,-7.8],[4.4,1.3,2.65],'feather',[-21,0,0],[0,6.1,-5.3]);
    }
    // Eyelid scaling must close about the pupils after the anatomy changes.
    const eyePieces=pieces.filter(p=>p.bone==='eyes');
    bones.get('eyes').pivot[1]=eyePieces.reduce((v,p)=>v+p.c.origin[1]+p.c.size[1]/2,0)/eyePieces.length;
    const palette=camel?{
        fur:baby?'#ce9f65':'#be8b50',hump:baby?'#d1a46d':'#bd864a',belly:baby?'#e8c590':'#dab07a',
        face:baby?'#d7ab73':'#c89659',muzzle:baby?'#e7c18d':'#d6a575',
        lip:'#aa7850',eyelid:'#9c7246',eye:'#342b25',ear:'#aa6951',joint:'#a68151',pad:'#76624f',tuft:'#715334',mane:'#8e623e'
    }:{
        feather:baby?'#f7df87':'#f6f3e9',belly:baby?'#e9c771':'#dbdcd4',
        wing:baby?'#eccf70':'#e7e8e4',wing_tip:baby?'#d9b965':'#ced5d6',
        eye_socket:baby?'#dccd91':'#e5e2d8',eye:'#292e2a',bill:baby?'#c99442':'#dd9b2c',
        bill_shadow:'#b77925',leg:'#b18537'
    };
    const canvas=document.createElement('canvas');
    canvas.width=canvas.height=camel?256:128;
    const ctx=canvas.getContext('2d');
    const channels=hex=>hex.match(/[a-f\d]{2}/gi).map(v=>parseInt(v,16));
    function tint(hex,value) {return '#'+channels(hex).map(x=>Math.max(0,Math.min(255,x+value)).toString(16).padStart(2,'0')).join('');}
    const faces=[];
    for (const piece of pieces) {
        const [x,y,z]=piece.c.size;
        for (const [side,dimensions] of Object.entries({north:[x,y],south:[x,y],east:[z,y],west:[z,y],up:[x,z],down:[x,z]})) {
            const min=piece.material==='eye'?3:1;
            const density=piece.pattern==='nostrils'||piece.pattern==='mouth'||piece.pattern==='web'?2:1;
            faces.push({piece,side,w:Math.max(min,Math.ceil(dimensions[0]*density)),h:Math.max(min,Math.ceil(dimensions[1]*density))});
        }
    }
    faces.sort((a,b)=>b.h-a.h||b.w-a.w);
    let u=1,v=1,row=0,serial=0;
    for (const f of faces) {
        if(u+f.w+1>canvas.width){v+=row+2;u=1;row=0;}
        if(v+f.h+1>canvas.height)throw Error('Animal atlas overflow '+variant);
        f.piece.c.uv??={}; f.piece.c.uv[f.side]={uv:[u,v],uv_size:[f.w,f.h]};
        const base=palette[f.piece.material], shade=f.side==='up'?5:f.side==='down'?-9:0;
        ctx.fillStyle=tint(base,shade);ctx.fillRect(u-1,v-1,f.w+2,f.h+2);
        const put=(x,y,w,h,c)=>{ctx.fillStyle=c;ctx.fillRect(u+x,v+y,w,h);};
        if(!['eye','eyelid','eye_socket','ear','lip'].includes(f.piece.material) && f.h>=4) {
            if(!['up','down'].includes(f.side)) {
                put(0,0,f.w,1,tint(base,shade+4));
                put(0,f.h-1,f.w,1,tint(base,shade-6));
            }
        }
        if (!['eye','ear','lip','pad'].includes(f.piece.material)) {
            // Sparse connected accents, no independent salt-and-pepper pixels.
            let seed=++serial*92821;
            const rand=()=>{seed=(Math.imul(seed,1664525)+1013904223)>>>0;return seed/4294967296;};
            const marks=Math.floor(f.w*f.h/(camel?40:47));
            for(let i=0;i<marks;i++){
                const x=1+Math.floor(rand()*Math.max(1,f.w-3)),y=1+Math.floor(rand()*Math.max(1,f.h-3));
                put(x,y,Math.min(2,f.w-x),1,tint(base,shade+(i%3?-5:6)));
            }
        }
        if(f.piece.name==='barrel'&&['east','west'].includes(f.side)){
            for(let col=0;col<f.w;col++){
                const t=(col+.5)/f.w;
                const hem=Math.round(f.h*(.16+.105*Math.sin(Math.PI*t)+(col%6===2?.045:0)));
                put(col,f.h-hem,1,hem,tint(palette.belly,-9));
                put(col,f.h-hem-1,1,1,tint(base,9));
                if(t>.15&&t<.84)put(col,0,1,1,tint(base,-9));
            }
        }
        if(f.piece.name.startsWith('shin_')&&f.h>2){
            put(0,f.h-2,f.w,2,tint(palette.belly,-10));
            put(0,f.h-1,f.w,1,tint(palette.belly,-18));
        }
        if(f.piece.name.startsWith('upper_')&&f.h>3){
            put(0,f.h-2,f.w,2,tint(base,-7));
            put(0,f.h-1,f.w,1,tint(base,-12));
        }
        if(f.piece.pattern==='eye' && ['east','west'].includes(f.side)) {
            put(0,0,1,1,'#fff4d9');
        }
        if(f.piece.pattern==='nostrils'&&f.side==='south') {
            const y=Math.floor(f.h*.38);
            put(1,y,2,1,'#70452e');put(f.w-3,y,2,1,'#70452e');
            put(2,y+1,1,1,'#945c3a');put(f.w-3,y+1,1,1,'#945c3a');
            put(0,f.h-1,f.w,1,'#855536');
            put(Math.floor((f.w-1)/2),f.h-2,2,1,'#af794f');
        }
        if(f.piece.pattern==='nostrils'&&['east','west'].includes(f.side)) {
            put(0,f.h-1,f.w,1,'#95613e');
            put(f.side==='east'?1:f.w-3,1,2,1,'#e2b485');
        }
        if(f.piece.pattern==='bill'&&f.side==='south'){
            put(0,f.h-1,f.w,1,tint(base,-15));
        }
        if(f.piece.pattern==='web'&&f.side==='up'&&f.w>=4){
            put(1,0,1,f.h,tint(base,-18));
            put(f.w-2,0,1,f.h,tint(base,-18));
        }
        if(f.piece.pattern==='toes'&&['up','south'].includes(f.side)&&f.w>2) {
            put(Math.floor(f.w/2),f.h-1,1,1,tint(base,-23));
        }
        if(f.piece.pattern==='wing'&&['east','west'].includes(f.side)) {
            put(0,f.h-1,f.w,1,tint(base,-9));
            for(let k=1;k<f.w-1;k+=3)put(k,Math.max(0,f.h-2),1,1,tint(base,-12));
        }
        u+=f.w+2;row=Math.max(row,f.h);
    }
    geometry.description.texture_width=canvas.width;
    geometry.description.texture_height=canvas.height;
    geometry.description.visible_bounds_width=camel?5:3;
    geometry.description.visible_bounds_height=camel?3.8:2.4;
    geometry.description.visible_bounds_offset=camel?[0,1.7,0]:[0,1,0];
    Modes.options.edit.select();
    Animation.all.slice().forEach(a=>a.remove(false));
    Outliner.root.slice().forEach(e=>e.remove());
    Texture.all.slice().forEach(t=>t.remove(false));
    Codecs.bedrock.parse(model,null);
    const png=canvas.toDataURL('image/png');
    new Texture({name:variant+'_entity.png'}).fromDataURL(png).add(false);
    Project.name=variant+'_SVE_refined';
    Canvas.updateAll();
    if(outputDirectory) {
        Blockbench.writeFile(outputDirectory+'/geo/entity/animal/'+variant+'_entity.geo.json',{content:JSON.stringify(model,null,2)+'\n'});
        Blockbench.writeFile(outputDirectory+'/textures/entity/animal/'+variant+'_entity.png',{savetype:'image',content:png});
    }
    return {model,cubes:pieces.length,atlas:[canvas.width,v+row+1],png};
}
