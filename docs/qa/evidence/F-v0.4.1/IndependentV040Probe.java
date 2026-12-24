import com.timeprice.app.domain.model.*;
import com.timeprice.app.domain.overlay.*;
import com.timeprice.app.domain.parser.*;
import com.timeprice.app.domain.recognition.*;
import com.timeprice.app.recognition.OcrLine;
import java.util.*;

public class IndependentV040Probe {
  static int pass=0, fail=0;
  static void check(String id, boolean ok, String detail) {
    if(ok) pass++; else fail++;
    System.out.println(id+"\t"+(ok?"PASS":"FAIL")+"\t"+detail.replace('\n',' ').replace('\t',' '));
  }
  static Bounds bd(int l,int t,int r,int b){return new Bounds(l,t,r,b);}
  static OcrBlock bl(String s,int l,int t,int r,int b){return new OcrBlock(s,bd(l,t,r,b));}
  static OcrLine ln(String s,int l,int t,int r,int b){return new OcrLine(s,bd(l,t,r,b),Collections.emptyList());}
  static PriceOutcome parse(List<OcrBlock> x){return PriceParser.INSTANCE.parse(x,800,1280,null);}
  static String out(PriceOutcome o){return o.getType()+" decision="+o.getDecision()+" price="+o.getPrice()+" candidates="+o.getAmbiguousCandidates()+" reason="+o.getReason();}
  static int argb(int r,int g,int b){return (0xFF<<24)|((r&255)<<16)|((g&255)<<8)|(b&255);}
  static void fill(PricePixelRegion r,int l,int t,int rr,int bb,int c){
    for(int y=Math.max(0,t);y<Math.min(r.getHeight(),bb);y++) for(int x=Math.max(0,l);x<Math.min(r.getWidth(),rr);x++) r.getPixels()[y*r.getWidth()+x]=c;
  }
  static void glyph(PricePixelRegion r,int x,int y,int w,int h,int sw,int c){
    fill(r,x,y,x+w,y+sw,c); fill(r,x,y+h-sw,x+w,y+h,c); fill(r,x,y,x+sw,y+h,c); fill(r,x+w-sw,y,x+w,y+h,c); fill(r,x,y+h/2-sw/2,x+w,y+h/2+(sw+1)/2,c);
  }
  static PricePixelRegion solid(int bg,int fg,int sw,int cellW,int gap){
    int w=240,h=100; PricePixelRegion r=new PricePixelRegion(w,h,new int[w*h]); Arrays.fill(r.getPixels(),bg);
    for(int i=0;i<4;i++) glyph(r,24+i*(cellW+gap),28,cellW,38,sw,fg);
    return r;
  }
  static PricePixelRegion gradient(boolean vertical,int c1,int c2,int fg,int sw){
    int w=240,h=100; int[] p=new int[w*h];
    for(int y=0;y<h;y++) for(int x=0;x<w;x++){
      double t=vertical?(double)y/(h-1):(double)x/(w-1);
      int rr=(int)Math.round(((c1>>16)&255)*(1-t)+((c2>>16)&255)*t);
      int gg=(int)Math.round(((c1>>8)&255)*(1-t)+((c2>>8)&255)*t);
      int bb=(int)Math.round((c1&255)*(1-t)+(c2&255)*t);
      p[y*w+x]=argb(rr,gg,bb);
    }
    PricePixelRegion r=new PricePixelRegion(w,h,p);
    for(int i=0;i<4;i++) glyph(r,24+i*48,28,34,38,sw,fg);
    return r;
  }
  static double luma(int c){double r=((c>>16)&255)/255.0,g=((c>>8)&255)/255.0,b=(c&255)/255.0;java.util.function.DoubleUnaryOperator f=v->v<=0.03928?v/12.92:Math.pow((v+0.055)/1.055,2.4);return .2126*f.applyAsDouble(r)+.7152*f.applyAsDouble(g)+.0722*f.applyAsDouble(b);}
  static double contrast(int a,int b){double x=luma(a),y=luma(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
  static int red(int c){return (c>>16)&255;} static int green(int c){return (c>>8)&255;} static int blue(int c){return c&255;}

  public static void main(String[] args){
    // 1. Accessibility label/value assembly and negatives.
    List<OcrBlock> merged=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("\u5230\u624b\u4ef7\uff1a",100,420,230,490),bl("\u00a5100",238,420,380,490)));
    PriceOutcome low=parse(merged);
    check("A01-split-label-value-low100",merged.size()==1&&low.getType()==PriceOutcomeType.PRICE&&low.getPrice()!=null&&low.getPrice()==100.0,"merged="+merged+" outcome="+out(low));
    List<OcrBlock> origSale=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("\u539f\u4ef7\uff1a",100,330,180,390),bl("\u00a5680",188,330,320,390),bl("\u5230\u624b\u4ef7\uff1a",100,420,230,490),bl("\u00a5100",238,420,380,490)));
    PriceOutcome os=parse(origSale);
    check("A02-original-excluded-sale100",origSale.size()==2&&os.getType()==PriceOutcomeType.PRICE&&os.getPrice()!=null&&os.getPrice()==100.0,"assembled="+origSale+" outcome="+out(os));
    List<OcrBlock> onlyOrig=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("\u539f\u4ef7\uff1a",100,330,180,390),bl("\u00a5680",188,330,320,390)));
    PriceOutcome oo=parse(onlyOrig);
    check("A03-original-label-negative",oo.getType()!=PriceOutcomeType.PRICE&&oo.getPrice()==null,"assembled="+onlyOrig+" outcome="+out(oo));
    List<OcrBlock> bareNum=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("100",238,420,320,490)));
    PriceOutcome bn=parse(bareNum);
    check("A04-bare-integer-not-promoted",bareNum.isEmpty()&&bn.getType()==PriceOutcomeType.NO_PRICE,"assembled="+bareNum+" outcome="+out(bn));
    List<OcrBlock> farNum=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("\u5230\u624b\u4ef7\uff1a",100,420,230,490),bl("100",520,420,610,490)));
    PriceOutcome fn=parse(farNum);
    check("A05-far-label-bare-number-no-promotion",farNum.isEmpty()&&fn.getType()==PriceOutcomeType.NO_PRICE,"assembled="+farNum+" outcome="+out(fn));
    List<OcrBlock> wrongRow=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("\u5230\u624b\u4ef7\uff1a",100,420,230,490),bl("100",238,540,320,610)));
    PriceOutcome wr=parse(wrongRow);
    check("A06-wrong-baseline-not-paired",wrongRow.isEmpty()&&wr.getType()==PriceOutcomeType.NO_PRICE,"assembled="+wrongRow+" outcome="+out(wr));
    List<OcrBlock> farCurrency=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("\u5230\u624b\u4ef7\uff1a",100,420,230,490),bl("\u00a5100",520,420,660,490)));
    check("A07-far-currency-not-fused-to-label",farCurrency.size()==1&&!farCurrency.get(0).getText().contains("\u5230\u624b\u4ef7"),"assembled="+farCurrency);
    List<OcrBlock> triple=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("\u5230\u624b\u4ef7\uff1a",100,420,230,490),bl("\u00a5",238,420,258,490),bl("100",264,420,370,490)));
    PriceOutcome tr=parse(triple);
    check("A08-three-node-label-symbol-number",tr.getType()==PriceOutcomeType.PRICE&&tr.getPrice()!=null&&tr.getPrice()==100.0,"assembled="+triple+" outcome="+out(tr));

    // 2. Ambiguous candidates, labels, positions, state text.
    List<OcrBlock> amb=List.of(bl("\u6d3b\u52a8\u4ef7\uff1a\u00a5199",70,420,400,490),bl("\u4f1a\u5458\u4ef7\uff1a\u00a5168",430,420,760,490),bl("\u539f\u4ef7\uff1a\u00a5299",70,510,400,580));
    PriceOutcome ao=parse(amb);
    List<PriceCandidate> cs=ao.getAmbiguousCandidates();
    boolean candOk=cs.size()==2&&cs.get(0).getValue()==199.0&&cs.get(1).getValue()==168.0&&"\u6d3b\u52a8\u4ef7".equals(cs.get(0).getLabel())&&"\u4f1a\u5458\u4ef7".equals(cs.get(1).getLabel())&&cs.get(0).getBounds().equals(bd(70,420,400,490))&&cs.get(1).getBounds().equals(bd(430,420,760,490));
    check("M01-ambiguous-199-168-excludes-original299",ao.getType()==PriceOutcomeType.UNCERTAIN&&ao.getDecision()==PriceDecision.AMBIGUOUS&&ao.getPrice()==null&&candOk,out(ao));
    StatusPresentation sp=StatusPresentationPolicy.INSTANCE.conflict(cs,null);
    check("M02-status-ball-label-and-detail",sp.getState()==LiveRecognitionState.AMBIGUOUS&&"\u591a\u4e2a\u4ef7\u683c\u5f85\u786e\u8ba4".equals(sp.getLabel())&&sp.getDetail()!=null&&sp.getDetail().contains("\u6d3b\u52a8\u4ef7 \u00a5199")&&sp.getDetail().contains("\u4f1a\u5458\u4ef7 \u00a5168")&&sp.getDetail().contains("\u65e0\u6cd5\u786e\u5b9a\u5b9e\u4ed8\u4ef7"),sp.toString());
    List<OcrBlock> ambSplit=AccessibilityPriceLineAssembler.INSTANCE.assemble(List.of(bl("\u6d3b\u52a8\u4ef7\uff1a",70,420,200,490),bl("199",208,420,310,490),bl("\u4f1a\u5458\u4ef7\uff1a",430,420,560,490),bl("168",568,420,670,490)));
    PriceOutcome aso=parse(ambSplit);
    boolean spOk=aso.getAmbiguousCandidates().size()==2&&aso.getAmbiguousCandidates().get(0).getValue()==199&&aso.getAmbiguousCandidates().get(1).getValue()==168;
    check("M03-split-accessibility-ambiguous-retains-two",aso.getDecision()==PriceDecision.AMBIGUOUS&&spOk,"assembled="+ambSplit+" outcome="+out(aso));
    PriceDebouncer db=new PriceDebouncer();
    db.submit(ao); db.submit(ao);
    PriceOutcome only168=parse(List.of(bl("\u4f1a\u5458\u4ef7\uff1a\u00a5168",430,420,760,490)));
    DebounceUpdate d1=db.submit(only168), dBack=db.submit(ao);
    check("M04-no-arbitrary-selection-from-transient-single-candidate",d1.getCommitted()==null&&dBack.getCommitted()==null,"d1="+d1+" back="+dBack+" committed="+db.committedKey());
    PriceOutcome single=parse(List.of(bl("\u5230\u624b\u4ef7\uff1a\u00a5100",100,420,400,490)));
    PriceDebouncer db2=new PriceDebouncer(); db2.submit(ao); db2.submit(ao); DebounceUpdate s1=db2.submit(single),s2=db2.submit(single);
    check("M05-ambiguous-to-single-restores-two-step-confirmation",s1.getCommitted()==null&&s2.getCommitted()!=null&&s2.getCommitted().getPrice()!=null&&s2.getCommitted().getPrice()==100.0,"s1="+s1+" s2="+s2);

    // 3. Preferences defaults and migration.
    AppPreferences pref=new AppPreferences();
    check("P01-new-default-prefer-in-place",pref.getPreferInPlaceOverlay(),"default="+pref.getPreferInPlaceOverlay());
    MigratedOverlayPreference v3=AppPreferenceMigration.INSTANCE.migrate(3,false);
    check("P02-v3-migrates-to-default-true",v3.getPreferenceVersion()==4&&v3.getPreferInPlaceOverlay(),v3.toString());
    MigratedOverlayPreference explicit=AppPreferenceMigration.INSTANCE.migrate(4,false);
    check("P03-v4-explicit-false-preserved",explicit.getPreferenceVersion()==4&&!explicit.getPreferInPlaceOverlay(),explicit.toString());
    MigratedOverlayPreference v0=AppPreferenceMigration.INSTANCE.migrate(0,null);
    check("P04-unversioned-null-defaults-true",v0.getPreferenceVersion()==4&&v0.getPreferInPlaceOverlay(),v0.toString());

    // 4. Cache removal and snapshot age.
    VerifiedPriceCache cache=new VerifiedPriceCache(2500,8);
    TrustedPriceEvaluator ev=new TrustedPriceEvaluator(cache,PriceParser.INSTANCE,800,1280);
    OcrLine line680=ln("\u5230\u624b\u4ef7\uff1a\u00a5680",100,420,620,490), line100=ln("\u5230\u624b\u4ef7\uff1a\u00a5100",100,420,620,490);
    FrameEvaluation f680=ev.evaluate(List.of(line680),"frame","s1",1000); SemanticPrice r680=ev.remember(f680.getOutcome(),List.of(line680),"frame","s1",1000);
    FrameEvaluation f100=ev.evaluate(List.of(line100),"frame","s1",1200); SemanticPrice r100=ev.remember(f100.getOutcome(),List.of(line100),"frame","s1",1200);
    FrameEvaluation back=ev.evaluate(List.of(line680),"frame","s1",1400); SemanticPrice rBack=ev.remember(back.getOutcome(),List.of(line680),"frame","s1",1400);
    check("C01-680-to-100-updates-and-discards-old-mapping",f100.getOutcome().getPrice()!=null&&f100.getOutcome().getPrice()==100.0&&!f100.getFromCache()&&r100!=null&&r100.getValue()==100.0&&cache.size()==2&&back.getOutcome().getPrice()!=null&&back.getOutcome().getPrice()==680.0&&!back.getFromCache(),"f100="+out(f100.getOutcome())+" cache="+cache.size()+" backFromCache="+back.getFromCache()+" back="+out(back.getOutcome()));
    FrameEvaluation warm=ev.evaluate(List.of(line680),"frame","s1",1600);
    check("C02-warm-same-semantic-context-hits",warm.getFromCache()&&warm.getOutcome().getPrice()!=null&&warm.getOutcome().getPrice()==680.0,"warm="+out(warm.getOutcome())+" fromCache="+warm.getFromCache());
    OcrLine bare100=ln("\u00a5100",100,420,620,490);
    boolean cacheStrong=PriceSemanticClassifier.INSTANCE.classify(List.of(bare100)).stream().anyMatch(x->x.getStrong());
    FrameEvaluation noStrong=ev.evaluate(List.of(bare100),"frame","s1",1700);
    check("C03-amount-only-region-not-cache-hit",!cacheStrong&&!noStrong.getFromCache(),"classifierStrong="+cacheStrong+" eval="+out(noStrong.getOutcome())+" fromCache="+noStrong.getFromCache());
    check("S01-snapshot-age-policy",AccessibilitySnapshotPolicy.INSTANCE.isFresh(1000,1500,4000,2500)&&!AccessibilitySnapshotPolicy.INSTANCE.isFresh(1000,1500,4001,2500)&&AccessibilitySnapshotPolicy.INSTANCE.isFresh(1000,1500,1500,2500)&&!AccessibilitySnapshotPolicy.INSTANCE.isFresh(1000,900,1200,2500)&&!AccessibilitySnapshotPolicy.INSTANCE.isFresh(0,1500,1600,2500),"boundary age/timestamp matrix");

    // 5. Overlay remeasure policy.
    ConfirmedPriceView old=new ConfirmedPriceView(100.0,bd(200,420,340,490),bd(200,420,340,490),800,1280);
    boolean rem=LivePricePolicy.INSTANCE.needsAccessibilityRemeasure(100.0,680.0);
    boolean sum=LivePricePolicy.INSTANCE.canReuseAmountAnchor(old,100.0,bd(100,420,620,490));
    boolean diff=LivePricePolicy.INSTANCE.needsAccessibilityRemeasure(100.0,100.0);
    check("O01-price-change-forces-uncover-remeasure",rem&&!diff&&sum,"changed="+rem+" same="+diff+" canReuseSame="+sum);

    // 6. Visual style regression and safety.
    PricePixelRegion light=solid(argb(255,255,255),argb(30,30,30),2,28,8);
    PriceVisualStyle ls=PriceVisualStyleAnalyzer.INSTANCE.analyze(light,bd(20,20,180,70),"\u00a5100");
    check("V01-light-background-foreground-extracted",ls.getBackgroundKind()==PriceBackgroundKind.SOLID&&contrast(ls.getForegroundArgb(),argb(30,30,30))<30&&contrast(ls.getBackgroundArgb(),argb(255,255,255))<20&&ls.getConfidence()>=0.32f,ls.toString());
    double ts=ls.getTextSizePx(), ih=ls.getInkHeightPx();
    check("V02-text-size-baseline-derived-from-ink",ih>=20&&Math.abs(ts-ih/0.72)<2.0&&ls.getBaselineOffsetPx()>=10&&ls.getBaselineOffsetPx()<=50,"ink="+ih+" textSize="+ts+" baseline="+ls.getBaselineOffsetPx());
    PricePixelRegion dark=solid(argb(18,24,38),argb(246,248,250),2,28,8);
    PriceVisualStyle ds=PriceVisualStyleAnalyzer.INSTANCE.analyze(dark,bd(20,20,180,70),"\u00a5100");
    check("V03-dark-background-light-foreground",ds.getBackgroundKind()==PriceBackgroundKind.SOLID&&luma(ds.getBackgroundArgb())<0.08&&luma(ds.getForegroundArgb())>0.7,ds.toString());
    PricePixelRegion red=solid(argb(255,255,255),argb(215,45,32),2,28,8);
    PriceVisualStyle rs=PriceVisualStyleAnalyzer.INSTANCE.analyze(red,bd(20,20,180,70),"\u00a5100");
    check("V04-red-price-keeps-red-foreground",red(rs.getForegroundArgb())>170&&red(rs.getForegroundArgb())>green(rs.getForegroundArgb())*2&&red(rs.getForegroundArgb())>blue(rs.getForegroundArgb())*2,rs.toString());
    int brightFg=argb(255,80,0); PricePixelRegion bright=solid(argb(255,255,255),brightFg,2,28,8);
    PriceVisualStyle bs=PriceVisualStyleAnalyzer.INSTANCE.analyze(bright,bd(20,20,180,70),"\u00a5100");
    double brightDist=Math.sqrt(Math.pow(red(bs.getForegroundArgb())-255,2)+Math.pow(green(bs.getForegroundArgb())-80,2)+Math.pow(blue(bs.getForegroundArgb()),2));
    check("V04b-common-bright-red-price-style-retained",!bs.isDegraded()&&brightDist<45.0,bs.toString()+" fgDistance="+brightDist+" contrast="+contrast(bs.getForegroundArgb(),bs.getBackgroundArgb()));
    PricePixelRegion grad=gradient(false,argb(242,242,242),argb(190,190,190),argb(25,25,25),2);
    PriceVisualStyle gs=PriceVisualStyleAnalyzer.INSTANCE.analyze(grad,bd(20,20,180,70),"\u00a5100");
    check("V05-horizontal-gradient-estimated",gs.getBackgroundKind()==PriceBackgroundKind.GRADIENT&&!gs.getGradientVertical()&&gs.getBackgroundEndArgb()!=null&&Math.abs(red(gs.getBackgroundArgb())-red(gs.getBackgroundEndArgb()))>=20,gs.toString());
    PricePixelRegion thin=solid(argb(255,255,255),argb(20,20,20),1,26,8);
    PricePixelRegion thick=solid(argb(255,255,255),argb(20,20,20),5,26,8);
    PriceVisualStyle ths=PriceVisualStyleAnalyzer.INSTANCE.analyze(thin,bd(20,20,180,70),"\u00a5100"), tks=PriceVisualStyleAnalyzer.INSTANCE.analyze(thick,bd(20,20,180,70),"\u00a5100");
    check("V06-stroke-weight-not-always-bold",ths.getFontWeight()!=PriceFontWeight.BOLD&&tks.getFontWeight()==PriceFontWeight.BOLD,"thin="+ths.getFontWeight()+" thick="+tks.getFontWeight()+" conf="+ths.getConfidence()+"/"+tks.getConfidence());
    PricePixelRegion narrow=solid(argb(255,255,255),argb(20,20,20),2,15,4);
    PriceVisualStyle nws=PriceVisualStyleAnalyzer.INSTANCE.analyze(narrow,bd(20,20,110,70),"\u00a5100");
    check("V07-narrow-digits-map-condensed",nws.getFontWidth()==PriceFontWidth.CONDENSED&&"sans-serif-condensed".equals(nws.getFontFamily()),nws.toString());
    int lowBg=argb(119,119,119), lowFg=argb(128,128,128);
    PriceVisualStyle lcs=PriceVisualStyleAnalyzer.INSTANCE.analyze(solid(lowBg,lowFg,2,28,8),bd(20,20,180,70),"\u00a5100");
    double lowContrast=contrast(lcs.getForegroundArgb(),lcs.getBackgroundArgb());
    check("V08-low-contrast-degrades-to-readable-4.5",lcs.isDegraded()&&lcs.getFallbackReason()!=null&&lowContrast>=4.5,"degraded="+lcs.isDegraded()+" contrast="+lowContrast+" style="+lcs);
    int cw=180,ch=90; int[] cp=new int[cw*ch]; int[] pal={argb(31,71,101),argb(210,76,52),argb(48,151,114),argb(226,203,72),argb(145,72,166)};
    for(int y=0;y<ch;y++) for(int x=0;x<cw;x++) cp[y*cw+x]=pal[((x/9)+(y/7)*3)%pal.length];
    PricePixelRegion complex=new PricePixelRegion(cw,ch,cp); PriceVisualStyle cxs=PriceVisualStyleAnalyzer.INSTANCE.analyze(complex,bd(10,15,170,75),"\u00a5100");
    check("V09-complex-background-safe-degrade",cxs.isDegraded()&&cxs.getFallbackReason()!=null&&cxs.getConfidence()<0.32f,cxs.toString());
    PriceVisualStyle tiny=PriceVisualStyleAnalyzer.INSTANCE.analyze(new PricePixelRegion(2,2,new int[]{0xFFFFFFFF,0xFFFFFFFF,0xFFFFFFFF,0xFFFFFFFF}),bd(0,0,2,2),"9");
    check("V10-insufficient-pixels-safe-degrade",tiny.isDegraded()&&tiny.getFallbackReason()!=null&&((tiny.getForegroundArgb()>>>24)==255)&&((tiny.getBackgroundArgb()>>>24)==255),tiny.toString());
    boolean allOpaque=((ls.getForegroundArgb()>>>24)==255)&&((ls.getBackgroundArgb()>>>24)==255)&&((ds.getForegroundArgb()>>>24)==255)&&((ds.getBackgroundArgb()>>>24)==255)&&((cxs.getForegroundArgb()>>>24)==255)&&((cxs.getBackgroundArgb()>>>24)==255);
    check("V11-success-and-fallback-colors-opaque",allOpaque,"alphas light/dark/complex/tiny checked");

    // 7. Compact formatter and fitter.
    CompactWorkTimeFormatter fmt=CompactWorkTimeFormatter.INSTANCE;
    boolean compact=String.valueOf(fmt.inlineDuration(48)).equals("48\u5206")&&String.valueOf(fmt.inlineDuration(598)).equals("9\u65f658\u5206")&&String.valueOf(fmt.inlineDuration(2333)).equals("38\u65f653\u5206")&&String.valueOf(fmt.inlineDuration(600)).equals("10\u65f6")&&String.valueOf(fmt.inlineDuration(60)).equals("1\u65f6");
    boolean full=String.valueOf(fmt.duration(598)).equals("9 \u5c0f\u65f6 58 \u5206");
    check("T01-compact-format-examples-and-full-detail",compact&&full,"48/598/2333/600/60="+fmt.inlineDuration(48)+" | "+fmt.inlineDuration(598)+" | "+fmt.inlineDuration(2333)+" | "+fmt.inlineDuration(600)+" | "+fmt.inlineDuration(60)+" full="+fmt.duration(598));
    FittedInlineText f1=InlinePriceTextFitter.INSTANCE.fit("9\u65f658\u5206",56f,140f,48f,12f);
    double width1=InlinePriceTextFitter.INSTANCE.widthUnits("9\u65f658\u5206")*f1.getTextSizePx()*f1.getHorizontalScale();
    check("T02-inline-fit-normal-fits-box",f1.getTextSizePx()<=45.12f&&width1<=140.01&&f1.getTextSizePx()>=12f,"fit="+f1+" estWidth="+width1);
    FittedInlineText f2=InlinePriceTextFitter.INSTANCE.fit("38\u65f653\u5206",40f,20f,30f,12f);
    double width2=InlinePriceTextFitter.INSTANCE.widthUnits("38\u65f653\u5206")*f2.getTextSizePx()*f2.getHorizontalScale();
    check("T03-inline-fit-extreme-narrow-never-overflows",width2<=20.01f&&f2.getTextSizePx()>=12f,"fit="+f2+" estWidth="+width2+" max=20");

    System.out.println("# SUMMARY pass="+pass+" fail="+fail);
    System.exit(fail==0?0:2);
  }
}
