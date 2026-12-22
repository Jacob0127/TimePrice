import com.timeprice.app.domain.parser.*;
import java.util.*;
public class R5ProductNameProbe {
  static int pass,fail;
  static OcrBlock b(String s,int l,int t,int r,int bot){return new OcrBlock(s,new Bounds(l,t,r,bot));}
  static PriceOutcome parse(OcrBlock... b){return PriceParser.INSTANCE.parse(List.of(b),1280,800,null);}
  static void check(String id,PriceOutcome o,boolean expectName){boolean ok=o.getType()==PriceOutcomeType.PRICE&&o.getPrice()!=null&&o.getPrice()==680.0&&(expectName?"静音保温杯".equals(o.getProductName()):o.getProductName()==null);if(ok)pass++;else fail++;System.out.println((ok?"PASS":"FAIL")+"\t"+id+"\t"+o);}
  public static void main(String[] a){
    OcrBlock p=b("¥680",554,346,725,412);
    check("split-label-value-same-row",parse(b("商品名称：",433,148,595,187),b("静音保温杯",608,148,804,187),p),true);
    check("split-value-leading-colon",parse(b("商品名称：",433,148,595,187),b("：  静音保温杯",608,148,804,187),p),true);
    check("below-price-controls-excluded",parse(p,b("低价高品",454,529,549,563),b("混合千扰",592,530,687,564),b("商品名称：",454,580,600,620),b("低价高品",608,580,760,620)),false);
    check("above-explicit-wins-below-noise",parse(b("商品名称：",433,148,595,187),b("静音保温杯",608,148,804,187),p,b("低价高品",454,529,549,563),b("混合千扰",592,530,687,564)),true);
    check("generic-near-same-row",parse(b("静音保温杯",80,340,400,400),p),true);
    System.out.println("# SUMMARY pass="+pass+" fail="+fail);
  }
}
