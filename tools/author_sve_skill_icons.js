/* Transparent 64px skill-card art, exported from the Blockbench canvas alongside the weapon projects. */
function authorSveSkillIcons(root) {
    const atlas=document.createElement('canvas');
    atlas.width=384;atlas.height=64;
    const ctx=atlas.getContext('2d');
    ctx.imageSmoothingEnabled=false;
    const palettes=[
        ['#151647','#242685','#1674d8','#42d9ff','#eeffff'],
        ['#211131','#34407b','#7087c6','#bbdcff','#fff8dd'],
        ['#260e23','#592137','#af3f24','#fa9425','#fff3a2']
    ];
    let p;
    function pixel(x,y,c) {
        x=Math.round(x);y=Math.round(y);
        if(x<0||x>=64||y<0||y>=64)return;
        ctx.fillStyle=typeof c==='number'?p[c]:c;ctx.fillRect(x,y,1,1);
    }
    function line(x,y,u,v,c,w=1) {
        const n=Math.max(1,Math.ceil(Math.hypot(u-x,v-y)));
        for(let i=0;i<=n;i++){
            for(let a=-Math.floor(w/2);a<=Math.floor(w/2);a++){
                for(let b=-Math.floor(w/2);b<=Math.floor(w/2);b++){
                    if(a*a+b*b<=w*w/4+.3)pixel(x+(u-x)*i/n+a,y+(v-y)*i/n+b,c);
                }
            }
        }
    }
    function poly(points,c){
        for(let y=0;y<64;y++){
            let xs=[];
            for(let i=0;i<points.length;i++){
                const [a,b]=points[i],[x,z]=points[(i+1)%points.length];
                if((b<=y&&z>y)||(z<=y&&b>y))xs.push(a+(x-a)*(y-b)/(z-b));
            }
            xs.sort((a,b)=>a-b);
            for(let i=1;i<xs.length;i+=2)for(let x=Math.ceil(xs[i-1]);x<=xs[i];x++)pixel(x,y,c);
        }
    }
    function spark(x,y,w=5){
        for(const [r,c] of [[w+1,0],[w,3],[w*.55,4]]){
            line(x-r,y,x+r,y,c,r>4?3:1);line(x,y-r,x,y+r,c,r>4?3:1);
        }
        pixel(x,y,4);
    }
    function crystal(x,y,s){
        const l=x-s,r=x+s,t=y-1.65*s,b=y+1.65*s;
        poly([[x,t-2],[l-2,y],[x,b+2],[r+2,y]],0);
        poly([[x,t],[l,y],[x,b],[r,y]],2);
        poly([[x,t],[l,y],[x,y]],4);
        poly([[x,t],[r,y],[x,y]],3);
        poly([[l,y],[x,y],[x,b]],3);
        line(l,y,x,b,1);line(x,t,x,b,4);
    }
    function orbit(x,y,r,h,rot,lo,hi,w){
        for(const [width,c] of [[w+4,0],[w+2,1],[w,3],[1,4]]){
            let prev;
            for(let i=0;i<=100;i++){
                const a=lo+(hi-lo)*i/100,dx=r*Math.cos(a),dy=h*Math.sin(a);
                const at=[x+dx*Math.cos(rot)-dy*Math.sin(rot),y+dy*Math.cos(rot)+dx*Math.sin(rot)];
                if(prev)line(...prev,...at,c,Math.max(1,Math.round(width*Math.pow(Math.sin(i*Math.PI/100),.43))));
                prev=at;
            }
        }
    }
    function shield(x,y,s) {
        const plate=(scale,c)=>{
            const r=s*scale;
            poly([[x-r,y-r*.75],[x-r*.5,y-r*.77],[x,y-r],[x+r*.5,y-r*.77],
                [x+r,y-r*.75],[x+r*.92,y+r*.16],[x+r*.58,y+r*.72],[x,y+r*1.13],
                [x-r*.58,y+r*.72],[x-r*.92,y+r*.16]],c);
        };
        plate(1.08,0);plate(1,4);plate(.88,2);plate(.82,1);plate(.73,2);
        poly([[x,y-.77*s],[x-.67*s,y-.55*s],[x-.65*s,y+.04*s],[x,y+.86*s]],3);
        poly([[x,y-.77*s],[x+.67*s,y-.55*s],[x+.65*s,y+.04*s],[x,y+.86*s]],1);
        line(x,y-.76*s,x,y+.8*s,4);
        crystal(x,y,s*.25);
    }
    function icon(i,art){
        ctx.save();ctx.translate(i*64,0);p=palettes[Math.floor(i/2)];art();ctx.restore();
    }
    icon(0,()=>{
        for(let i=0;i<3;i++){
            let dx=17+i*13,dy=9+i*7;
            for(const [c,w] of [[0,7],[2,5],[3,3],[4,1]])line(11,53,dx+10,dy,c,w);
            crystal(dx+10,dy,4);
        }
        spark(10,53,7);spark(54,12,3);spark(16,28,3);
    });
    icon(1,()=>{
        orbit(32,41,28,12,-.18,0,6.25,4);orbit(32,42,22,8,.18,.3,6.1,2);
        for(const x of [15,49])crystal(x,30,5);
        crystal(32,21,10);spark(24,10,4);spark(47,48,4);spark(7,39,3);
    });
    icon(2,()=>{
        shield(31,30,24);spark(11,13,5);spark(54,29,4);spark(35,51,3);
    });
    icon(3,()=>{
        for(let i=0;i<4;i++){
            let y=17+8*i;line(2,y+8,28,y,0,5);line(3,y+8,28,y,3,3);line(3,y+7,28,y-1,4);
        }
        shield(32,29,18);
        orbit(34,31,22,25,-.2,-1.4,1.38,5);spark(54,24,6);spark(54,41,3);
    });
    icon(4,()=>{
        orbit(31,34,32,12,-.64,-.05,3.7,8);orbit(31,31,29,9,-.64,.1,3.3,3);
        poly([[9,17],[15,10],[41,34],[44,45],[33,42]],0);
        poly([[11,17],[15,13],[40,35],[42,42],[33,40]],2);
        line(12,16,39,40,4,3);line(14,31,28,17,0,5);line(14,31,28,17,3,3);
        spark(43,39,7);spark(15,48,4);spark(53,17,3);
    });
    icon(5,()=>{
        orbit(31,45,28,10,0,0,6.25,3);
        for(let i=0;i<5;i++){
            const x=6+i*13;let x2=x+(i%2?-5:5);
            for(const [c,w] of [[0,7],[2,5],[3,3],[4,1]]){
                line(32,40,x2,33,c,w);line(x2,33,x,16+Math.abs(2-i)*5,c,w);
            }
        }
        poly([[27,6],[37,6],[36,37],[32,44],[28,37]],0);
        poly([[29,7],[35,7],[34,36],[32,41],[30,36]],3);
        line(32,7,32,38,4,3);line(20,15,44,15,0,5);line(20,15,44,15,3,3);
        spark(32,42,8);spark(12,16,3);spark(52,21,3);
    });
    const file=root+'/src/main/resources/assets/stardewcraftsve/textures/gui/weapon_skill/sve_skills.png';
    Blockbench.writeFile(file,{content:atlas.toDataURL(),savetype:'image'});
    const tile=document.createElement('canvas');
    tile.width=tile.height=64;
    const hud=tile.getContext('2d');
    ['crystal_banishment','prismatic_pulse','heavy_guard','bulwark_bash','sundering_cleave','earthsplitter'].forEach((name,i)=>{
        hud.clearRect(0,0,64,64);
        hud.drawImage(atlas,i*64,0,64,64,0,0,64,64);
        Blockbench.writeFile(file.replace('sve_skills.png',name+'.png'),{content:tile.toDataURL(),savetype:'image'});
    });
    return {file,width:atlas.width,height:atlas.height};
}
