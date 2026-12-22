import com.timeprice.app.domain.history.*;
import com.timeprice.app.domain.parser.*;
import java.util.*;
public class R6FeatureProbe {
  static int pass,fail;
  static void check(String id,boolean ok,String detail){if(ok)pass++;else fail++;System.out.println((ok?"PASS":"FAIL")+"\t"+id+"\t"+detail);}
  static OcrBlock b(String s,int l,int t,int r,int bot){return new OcrBlock(s,new Bounds(l,t,r,bot));}
  static PriceOutcome parse(OcrBlock... x){return PriceParser.INSTANCE.parse(List.of(x),1280,800,null);}
  static PriceOutcome price(double p,String name){return new PriceOutcome(PriceOutcomeType.PRICE,p,0,name,"","");}
  public static void main(String[] a){
    OcrBlock price=b("¥680",554,346,725,412);
    for(String line:List.of("商品各祢:静音保温杯","商品各称：静音保温杯","商品称:静音保温杯","商品各名称：静音保温杯")){
      PriceOutcome o=parse(b(line,433,148,804,187),price);check("confused-inline "+line,o.getType()==PriceOutcomeType.PRICE&&o.getPrice()==680.0&&"静音保温杯".equals(o.getProductName()),o.toString());
    }
    for(String label:List.of("商品各祢：","商品各称:","商品称：")){
      PriceOutcome o=parse(b(label,433,148,595,187),b("静音保温杯",608,148,804,187),price);check("confused-split "+label,o.getType()==PriceOutcomeType.PRICE&&o.getPrice()==680.0&&"静音保温杯".equals(o.getProductName()),o.toString());
    }
    PriceOutcome neg=parse(b("商品推荐:静音保温杯",433,148,804,187),price);check("non-label-prefix-not-name",neg.getType()==PriceOutcomeType.PRICE&&neg.getPrice()==680.0&&neg.getProductName()==null,neg.toString());

    PriceDebouncer d=new PriceDebouncer(); PriceOutcome unnamed=price(680.0,null),named=price(680.0,"静音保温杯"),other=price(680.0,"静音保温杯 Pro");
    DebounceUpdate u1=d.submit(unnamed),u2=d.submit(unnamed);check("debounce-empty-first-commit",u1.getCommitted()==null&&u2.getCommitted()!=null&&u2.getCommitted().getProductName()==null,"u1="+u1+" u2="+u2+" key="+d.committedKey());
    DebounceUpdate n1=d.submit(named),n2=d.submit(named);check("debounce-name-enrich-two-observations",n1.getCommitted()==null&&n2.getCommitted()!=null&&"静音保温杯".equals(n2.getCommitted().getProductName())&&"price:680|name:静音保温杯".equals(d.committedKey()),"n1="+n1+" n2="+n2+" key="+d.committedKey());
    DebounceUpdate m1=d.submit(unnamed),m2=d.submit(unnamed);check("debounce-no-downgrade-to-empty",m1.getCommitted()==null&&m2.getCommitted()==null&&"price:680|name:静音保温杯".equals(d.committedKey()),"m1="+m1+" m2="+m2+" key="+d.committedKey());
    DebounceUpdate c1=d.submit(other),c2=d.submit(other);check("debounce-credible-name-correction",c1.getCommitted()==null&&c2.getCommitted()!=null&&"静音保温杯 Pro".equals(c2.getCommitted().getProductName()),"c1="+c1+" c2="+c2+" key="+d.committedKey());
    PriceDebouncer nd=new PriceDebouncer();PriceOutcome low=price(100.0,null);nd.submit(low);DebounceUpdate low2=nd.submit(low);check("debounce-new-price-empty-still-commits",low2.getCommitted()!=null&&low2.getCommitted().getPrice()==100.0,"second low="+low2);

    HistoryWriteGate g=new HistoryWriteGate();
    HistoryWriteAction a1=g.decide(5,"price:680","");HistoryWriteAction a2=g.decide(5,"price:680","静音保温杯");HistoryWriteAction a3=g.decide(5,"price:680","静音保温杯");HistoryWriteAction a4=g.decide(5,"price:680","");HistoryWriteAction a5=g.decide(5,"price:680","静音保温杯 Pro");HistoryWriteAction a6=g.decide(5,"price:680","静音保温杯 Pro");HistoryWriteAction a7=g.decide(6,"price:680","静音保温杯 Pro");HistoryWriteAction a8=g.decide(6,"price:100","静音保温杯 Pro");
    check("gate-blank-then-name-in-place",a1==HistoryWriteAction.INSERT&&a2==HistoryWriteAction.UPDATE_NAME&&a3==HistoryWriteAction.IGNORE&&a4==HistoryWriteAction.IGNORE,"actions="+a1+","+a2+","+a3+","+a4);
    check("gate-correction-in-place-no-downgrade",a5==HistoryWriteAction.UPDATE_NAME&&a6==HistoryWriteAction.IGNORE,"actions="+a5+","+a6);
    check("gate-new-revision-or-price-inserts",a7==HistoryWriteAction.INSERT&&a8==HistoryWriteAction.INSERT,"actions="+a7+","+a8);
    g.reset();HistoryWriteAction resetAction=g.decide(6,"price:100","静音保温杯 Pro");check("gate-reset-reinserts",resetAction==HistoryWriteAction.INSERT,"after reset="+resetAction);
    System.out.println("# SUMMARY pass="+pass+" fail="+fail);
  }
}
