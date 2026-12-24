import com.timeprice.app.domain.overlay.*;
import com.timeprice.app.domain.parser.*;
import java.util.*;
public class IndependentV042Probe {
 static int pass=0,fail=0;
 static void chk(String id,boolean ok,String d){if(ok)pass++;else fail++;System.out.println(id+"\t"+(ok?"PASS":"FAIL")+"\t"+d);}
 static Bounds b(int l,int t,int r,int bt){return new Bounds(l,t,r,bt);}
 static OcrBlock bl(String s,int l,int t,int r,int bt){return new OcrBlock(s,b(l,t,r,bt));}
 static PriceOutcome ps(List<OcrBlock> x,int w,int h){return PriceParser.INSTANCE.parse(x,w,h,null);}
 static int argb(int r,int g,int b){return (0xFF<<24)|((r&255)<<16)|((g&255)<<8)|(b&255);}
 static int red(int c){return (c>>16)&255;} static int green(int c){return (c>>8)&255;} static int blue(int c){return c&255;}
 static PricePixelRegion region(int w,int h,int bg){int[] p=new int[w*h];Arrays.fill(p,bg);return new PricePixelRegion(w,h,p);}
 static void rect(PricePixelRegion r,int l,int t,int rr,int bt,int c){for(int y=t;y<bt;y++)for(int x=l;x<rr;x++)r.getPixels()[y*r.getWidth()+x]=c;}
 public static void main(String[] a){
  // D1 ambiguous rows and state transition boundaries.
  List<OcrBlock> split=List.of(bl("\u6d3b\u52a8\u4ef7\uff1a",498,245,746,320),bl("\uffe5199",556,341,721,404),bl("\u4f1a\u5458\u4ef7\uff1a",493,449,750,531),bl("\uffe5168",554,552,725,618),bl("\u539f\u4ef7\uff1a\uffe5299",431,671,617,711));
  PriceOutcome ao=ps(split,1280,800); List<PriceCandidate> cs=ao.getAmbiguousCandidates();
  boolean ok=ao.getDecision()==PriceDecision.AMBIGUOUS&&ao.getPrice()==null&&cs.size()==2&&cs.get(0).getValue()==199&&cs.get(1).getValue()==168&&"\u6d3b\u52a8\u4ef7".equals(cs.get(0).getLabel())&&"\u4f1a\u5458\u4ef7".equals(cs.get(1).getLabel())&&cs.get(0).getBounds().equals(b(556,341,721,404))&&cs.get(1).getBounds().equals(b(554,552,725,618));
  chk("D1-01-separated-rows-199-168-structured-label-bounds-original-excluded",ok,ao.toString());
  List<OcrBlock> scoreGap=List.of(bl("\u9759\u97f3\u4fdd\u6e29\u676f",300,120,650,170),bl("\u6d3b\u52a8\u4ef7\uff1a",300,200,500,255),bl("\u00a5199",300,265,460,325),bl("\u4f1a\u5458\u4ef7\uff1a",1170,400,1279,455),bl("\u00a5168",1200,470,1280,530));
  PriceOutcome sg=ps(scoreGap,1280,800);
  chk("D1-02-two-strong-label-evidence-ambiguous-despite-layout-score-gap",sg.getDecision()==PriceDecision.AMBIGUOUS&&sg.getAmbiguousCandidates().size()==2,sg.toString());
  List<OcrBlock> oneLabelBare=List.of(bl("\u5230\u624b\u4ef7\uff1a\u00a5680",100,280,500,340),bl("\u00a5520",100,700,380,760));
  PriceOutcome lb=ps(oneLabelBare,800,1280);
  chk("D1-03-list-one-labeled-plus-plain-does-not-force-ambiguous",lb.getDecision()==PriceDecision.CONFIRMED&&lb.getPrice()!=null&&lb.getPrice()==680.0,lb.toString());
  List<OcrBlock> twoLabeledCards=List.of(bl("\u9759\u97f3\u4fdd\u6e29\u676f",100,120,500,170),bl("\u5230\u624b\u4ef7\uff1a\u00a5680",100,200,400,260),bl("\u5546\u54c1\u4e8c",700,1060,790,1090),bl("\u5230\u624b\u4ef7\uff1a\u00a5520",1180,1080,1279,1140));
  PriceOutcome tl=ps(twoLabeledCards,800,1280);
  chk("D1-04-list-two-ordinary-labeled-cards-not-blanket-ambiguous",tl.getDecision()!=PriceDecision.AMBIGUOUS,tl.toString());
  AmbiguousPriceConfirmationTracker tr=new AmbiguousPriceConfirmationTracker(650L);
  AmbiguityObservation o1=tr.observe(ao,1000L),o2=tr.observe(ao,1300L),o3=tr.observe(ao,1649L),o4=tr.observe(ao,1650L);
  chk("D1-05-650ms-and-two-observations-boundary",o1==AmbiguityObservation.PENDING&&o2==AmbiguityObservation.PENDING&&o3==AmbiguityObservation.PENDING&&o4==AmbiguityObservation.CONFIRMED,"o1="+o1+" o2="+o2+" o3="+o3+" o4="+o4);
  PriceOutcome single=ps(List.of(bl("\u4f1a\u5458\u4ef7\uff1a\u00a5168",554,552,725,618)),1280,800);
  AmbiguousPriceConfirmationTracker h=new AmbiguousPriceConfirmationTracker(650L);h.observe(ao,1000L);AmbiguityObservation hp=h.observe(single,1100L),late=h.observe(single,2601L);
  chk("D1-06-brief-single-holds-1500ms-then-clears",hp==AmbiguityObservation.HOLD_PRICE&&late==AmbiguityObservation.NONE,"hold="+hp+" late="+late);
  PriceOutcome alt=ps(List.of(bl("\u6d3b\u52a8\u4ef7\uff1a\u00a5199",100,300,420,360),bl("\u4f1a\u5458\u4ef7\uff1a\u00a5188",100,450,420,510)),800,1280);
  AmbiguousPriceConfirmationTracker ch=new AmbiguousPriceConfirmationTracker(650L);ch.observe(ao,1000L);AmbiguityObservation c1=ch.observe(alt,1200L),c2=ch.observe(alt,1650L),c3=ch.observe(alt,1851L);
  chk("D1-07-candidate-set-change-resets-confirmation-clock",c1==AmbiguityObservation.PENDING&&c2==AmbiguityObservation.PENDING&&c3==AmbiguityObservation.CONFIRMED,"c1="+c1+" c2="+c2+" c3="+c3);

  // D2 inline layout, row expansion, blockers, and H:MM fallback.
  PriceVisualStyle st=new PriceVisualStyle(argb(12,24,29),argb(255,255,255),null,false,PriceBackgroundKind.SOLID,76.39f,55,45f,1f,PriceFontWeight.BOLD,PriceFontWidth.NORMAL,"sans-serif",0f,0.95f,null);
  float pref=InlineTextLayoutPolicy.INSTANCE.preferredTextSizePx(st,80f);
  chk("D2-01-55px-original-ink-raises-preferred-size-to-55",Math.abs(pref-55f)<0.05f,"preferred="+pref);
  InlineTextPlan wide=InlineTextLayoutPolicy.INSTANCE.choose("38\u65f653\u5206","38:53",55f,250f,80f,12f);
  chk("D2-02-ample-background-keeps-full-CJK-and-height",wide.getForm()==InlineTimeForm.FULL_UNITS&&"38\u65f653\u5206".equals(wide.getText())&&wide.getFitted().getTextSizePx()>=48.4f&&wide.getPredictedInkHeightPx()>=49.4f,wide.toString());
  InlineTextPlan narrow=InlineTextLayoutPolicy.INSTANCE.choose("38\u65f653\u5206","38:53",55f,120f,80f,12f);
  double nw=InlinePriceTextFitter.INSTANCE.widthUnits(narrow.getText())*narrow.getFitted().getTextSizePx()*narrow.getFitted().getHorizontalScale();
  chk("D2-03-constrained-row-switches-to-H:MM-without-overflow",narrow.getForm()==InlineTimeForm.COLON&&nw<=120.02&&narrow.getFitted().getTextSizePx()>28.3f,narrow.toString()+" width="+nw);
  InlineTextPlan veryNarrow=InlineTextLayoutPolicy.INSTANCE.choose("123\u65f645\u5206","123:45",55f,20f,80f,12f);
  double vnw=InlinePriceTextFitter.INSTANCE.widthUnits(veryNarrow.getText())*veryNarrow.getFitted().getTextSizePx()*veryNarrow.getFitted().getHorizontalScale();
  chk("D2-04-multidigit-extreme-width-stays-in-box-and-keeps-readable-size",vnw<=20.02&&veryNarrow.getFitted().getTextSizePx()>=12f,veryNarrow.toString()+" width="+vnw);
  PricePixelRegion white=region(800,90,argb(255,255,255)); Bounds anchor=b(300,20,464,80);
  InlineRowSpace rightOnly=InlineRowSpaceAnalyzer.INSTANCE.analyze(white,anchor,st,List.of(b(150,20,296,80),b(600,20,700,80)),164,3);
  chk("D2-05-right-only-background-expands-but-stops-before-label-and-neighbor",rightOnly!=null&&rightOnly.getLeftExtraPx()==0&&rightOnly.getRightExtraPx()>20&&rightOnly.getRightExtraPx()<=132,"rightOnly="+rightOnly);
  InlineRowSpace leftOnly=InlineRowSpaceAnalyzer.INSTANCE.analyze(white,anchor,st,List.of(b(468,20,600,80)),164,3);
  chk("D2-06-left-only-background-can-expand-independently",leftOnly!=null&&leftOnly.getLeftExtraPx()>20&&leftOnly.getRightExtraPx()==0,"leftOnly="+leftOnly);
  PricePixelRegion barrier=region(800,90,argb(255,255,255));rect(barrier,520,0,524,90,argb(15,15,15));
  InlineRowSpace stop=InlineRowSpaceAnalyzer.INSTANCE.analyze(barrier,anchor,st,List.of(),164,3);
  chk("D2-07-row-scan-stops-at-first-background-change",stop!=null&&stop.getRightExtraPx()<=56,"stop="+stop);
  PriceVisualStyle degraded=PriceVisualStyleAnalyzer.INSTANCE.fallbackStyle(anchor,"complex"); PriceVisualStyle grad=st.copy(st.getForegroundArgb(),st.getBackgroundArgb(),argb(220,220,220),false,PriceBackgroundKind.GRADIENT,st.getTextSizePx(),st.getInkHeightPx(),st.getBaselineOffsetPx(),1f,st.getFontWeight(),st.getFontWidth(),st.getFontFamily(),0f,st.getConfidence(),null);
  InlineRowSpace noDeg=InlineRowSpaceAnalyzer.INSTANCE.analyze(white,anchor,degraded,List.of(),164,3),noGrad=InlineRowSpaceAnalyzer.INSTANCE.analyze(white,anchor,grad,List.of(),164,3);
  chk("D2-08-degraded-and-gradient-never-expand",noDeg==null&&noGrad==null,"degraded="+noDeg+" gradient="+noGrad);
  Bounds vertical=b(297,17,467,83); Bounds expanded=InlineTextLayoutPolicy.INSTANCE.coverBounds(anchor,vertical,new InlineRowSpace(0,200),"38\u65f653\u5206",55f);
  chk("D2-09-single-side-cover-expansion-respects-blocked-left-and-row-limit",expanded.getLeft()>=anchor.getLeft()&&expanded.getRight()<=anchor.getRight()+200&&expanded.getRight()>vertical.getRight(),"expanded="+expanded);
  InlineTextPlan extreme=InlineTextLayoutPolicy.INSTANCE.choose("38\u65f653\u5206","38:53",55f,1f,30f,12f);
  double ew=InlinePriceTextFitter.INSTANCE.widthUnits(extreme.getText())*extreme.getFitted().getTextSizePx()*extreme.getFitted().getHorizontalScale();
  chk("D2-10-1px-row-never-allows-geometric-overflow",ew<=1.02,"plan="+extreme+" estWidth="+ew);

  System.out.println("# SUMMARY pass="+pass+" fail="+fail); System.exit(fail==0?0:2);
 }
}
