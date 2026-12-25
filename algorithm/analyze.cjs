// Reference implementation of the move ratings. Usage: node analyze.cjs game.pgn [depth] > out.json
const {Chess}=require('chess.js'),fs=require('fs'),{spawn}=require('child_process'),path=require('path');
const DEPTH=+(process.argv[3]||16), T=JSON.parse(fs.readFileSync(path.join(__dirname,'thresholds.json')));
const V={p:1,n:3,b:3,r:5,q:9,k:0};
const src=new Chess(); src.loadPgn(fs.readFileSync(process.argv[2],'utf8'));
const moves=src.history({verbose:true}), hdr=src.getHeaders();
const epd=f=>f.split(' ').slice(0,4).join(' ');
// Book: every position on the way to a named opening
const book=new Map();
for(const l of 'abcde')for(const row of fs.readFileSync(path.join(__dirname,'openings',l+'.tsv'),'utf8').trim().split('\n').slice(1)){
  const [eco,name,pgn]=row.split('\t'),c=new Chess();
  for(const m of pgn.split(' ').filter(x=>!/^\d+\./.test(x))){c.move(m);const k=epd(c.fen());if(!book.has(k))book.set(k,null);}
  book.set(epd(c.fen()),{eco,name});
}
const e=spawn('node',[path.join(__dirname,'stockfish-18-lite-single.js')]);let buf='',cb;
e.stdout.on('data',d=>{buf+=d;let i;while((i=buf.indexOf('\n'))>=0){const l=buf.slice(0,i).trim();buf=buf.slice(i+1);cb&&cb(l);}});
const send=s=>e.stdin.write(s+'\n');
const until=(cmd,re,on)=>new Promise(r=>{cb=l=>{on&&on(l);if(re.test(l))r(l)};send(cmd)});
async function evalPos(fen){
  const c=new Chess(fen),w=c.turn()=='w'?1:-1;
  if(c.isCheckmate())return{over:true,lines:[{mate:0,win:w>0?0:100,pv:[]}]};
  if(c.isDraw())return{over:true,lines:[{cp:0,win:50,pv:[]}]};
  const L={};send('position fen '+fen);
  await until('go depth '+DEPTH,/^bestmove/,l=>{const m=l.match(/multipv (\d+) score (cp|mate) (-?\d+)(?! \w*bound).* pv (.+)$/);if(m)L[m[1]]={[m[2]]:w*+m[3],pv:m[4].split(' ')}});
  const lines=Object.values(L);
  for(const x of lines)x.win=x.mate!=null?(x.mate>0?100:0):100/(1+Math.exp(-T.winSlope*Math.max(-1000,Math.min(1000,x.cp))));
  return{lines};
}
const uci=m=>m.from+m.to+(m.promotion||'');
// Static exchange on a square: gain for the side to move (optimal captures, least valuable attacker first)
function see(c,sq){
  const caps=c.moves({verbose:true}).filter(m=>m.to==sq&&m.captured).sort((a,b)=>V[a.piece]-V[b.piece]);
  if(!caps.length)return 0;const m=caps[0];c.move(m);const g=V[m.captured]-see(c,sq);c.undo();return Math.max(0,g);
}
// Offered material. A piece that was already hanging only counts if a rook or queen is left there voluntarily.
function sacrifice(fen,m){
  const c=new Chess(fen),check=c.inCheck();c.move(m);const got=m.captured?V[m.captured]:0;let worst=0;
  const p=fen.split(' ');p[1]=p[1]=='w'?'b':'w';p[3]='-';const vorher=new Chess(p.join(' '),{skipValidation:true});
  for(const sq of new Set(c.moves({verbose:true}).filter(x=>x.captured&&V[x.captured]>=3).map(x=>x.to))){
    const v=see(c,sq),hing=sq!=m.to&&see(vorher,sq)>=v;
    if(hing&&(check||v<5))continue;
    worst=Math.max(worst,v-got);
  }
  return worst;
}
const sanLine=(fen,pv,n=8)=>{const c=new Chess(fen),o=[];for(const u of pv.slice(0,n)){try{o.push(c.move({from:u.slice(0,2),to:u.slice(2,4),promotion:u[4]}).san)}catch{break}}return o};
const lineFens=(fen,pv,n=6)=>{const c=new Chess(fen),o=[];for(const u of pv.slice(0,n)){try{c.move({from:u.slice(0,2),to:u.slice(2,4),promotion:u[4]});o.push({fen:c.fen().split(' ')[0],from:u.slice(0,2),to:u.slice(2,4)})}catch{break}}return o};
function gameAcc(wins){ // harmonic mean of the move accuracies: a few big mistakes weigh heavily
  return s=>{const a=[];for(let i=s;i<wins.length-1;i+=2)a.push(acc(Math.max(0,(s?-1:1)*(wins[i]-wins[i+1]))));
    return a.length?a.length/a.reduce((x,v)=>x+1/v,0):100};
}
const acc=l=>T.moveScale*Math.exp(-T.moveDecay*l)+100-T.moveScale;
(async()=>{
  await until('uci',/^uciok/);send('setoption name MultiPV value 2');await until('isready',/^readyok/);
  const fens=[moves[0].before,...moves.map(m=>m.after)],ev=[];
  for(const f of fens){ev.push(await evalPos(f));process.stderr.write('.')}
  let inBook=true,opening=null,prevLoss=0;const out=[];
  moves.forEach((m,i)=>{
    const s=m.color=='w'?1:-1,pov=w=>s>0?w:100-w,A=ev[i],B=ev[i+1],b1=A.lines[0],b2=A.lines[1];
    const before=pov(b1.win),after=pov(B.lines[0].win),top=b1.pv[0]==uci(m),loss=top?0:Math.max(0,before-after),realLoss=Math.max(0,before-after);
    const k=epd(m.after);inBook=inBook&&book.has(k)&&loss<=5;if(inBook&&book.get(k))opening=book.get(k);
    const c=new Chess(m.after),sac=sacrifice(m.before,m),second=b2?pov(b2.win):0;
    const hang=m.captured?(()=>{return see(new Chess(m.before),m.to)})():0;
    let q;
    if(inBook)q='book';
    else if(new Chess(m.before).moves().length==1)q='forced';
    else if(c.isCheckmate())q='best';
    else if(realLoss<=T.brilliant.maxLoss&&sac>=T.brilliant.minSacrifice&&after>=50&&second<=T.brilliant.maxSecond)q='brilliant';
    else if(top&&!new Chess(m.before).inCheck()&&realLoss<=T.great.maxLoss&&before-second>=T.great.minGap&&second<=T.great.maxSecond&&hang<2)q='great';
    else if(top||loss==0)q='best';
    else if(loss<=2)q='excellent';else if(loss<=5)q='good';
    else if(before<=T.decided||after>=100-T.decided)q='good'; // long decided: no blame
    else{q=loss<=10?'inaccuracy':loss<=20?'mistake':'blunder';
      if(after>=T.miss.minAfter&&((s*(b1.mate||0)>0)||(prevLoss>=T.miss.minGift&&loss>=prevLoss*T.miss.share)))q='miss';}
    prevLoss=loss;
    out.push({n:i,san:m.san,from:m.from,to:m.to,c:m.color,q,loss:+loss.toFixed(1),win:+B.lines[0].win.toFixed(1),cp:B.lines[0].cp,mate:B.lines[0].mate,fen:m.after,
      best:sanLine(m.before,b1.pv),bestFens:lineFens(m.before,b1.pv),bestUci:b1.pv[0],reply:sanLine(m.after,B.lines[0].pv),sac,second:+second.toFixed(1)});
  });
  const ga=gameAcc(ev.map(x=>x.lines[0].win));
  if(process.env.EVALS)fs.writeFileSync(process.env.EVALS,JSON.stringify(ev.map(x=>x.lines)));
  console.log(JSON.stringify({hdr,opening,acc:{w:+ga(0).toFixed(1),b:+ga(1).toFixed(1)},startFen:moves[0].before,moves:out}));e.kill();process.exit();
})();
