import com.timeprice.app.domain.parser.*;
import java.util.*;

/** R2 independent, expectation-first parser boundary probe. Not derived from engineer tests. */
public class RegressionProbeR2 {
    static int pass, fail;
    static OcrBlock b(String s){ return new OcrBlock(s,new Bounds(100,700,800,770)); }
    static OcrBlock b(String s,int l,int t,int r,int bot){ return new OcrBlock(s,new Bounds(l,t,r,bot)); }
    static PriceOutcome parse(String s){ return PriceParser.INSTANCE.parse(List.of(b(s)),1080,2400,null); }
    static PriceOutcome parse(OcrBlock... blocks){ return PriceParser.INSTANCE.parse(List.of(blocks),1080,2400,null); }
    static void expectPrice(String group,String input,double expected){
        PriceOutcome r=parse(input); boolean ok=r.getType()==PriceOutcomeType.PRICE&&r.getPrice()!=null&&Math.abs(r.getPrice()-expected)<1e-9;
        record(group,input,ok,"expected PRICE "+expected+" actual "+r.getType()+":"+r.getPrice()+" raw="+r.getRawText());
    }
    static void expectNoPrice(String group,String input){
        PriceOutcome r=parse(input); boolean ok=r.getType()!=PriceOutcomeType.PRICE;
        record(group,input,ok,"expected not-PRICE actual "+r.getType()+":"+r.getPrice()+" raw="+r.getRawText());
    }
    static void expectType(String group,String input,PriceOutcomeType t,PriceOutcome r){
        boolean ok=r.getType()==t&&(t!=PriceOutcomeType.PRICE||r.getPrice()!=null);
        record(group,input,ok,"expected "+t+" actual "+r.getType()+":"+r.getPrice()+" raw="+r.getRawText());
    }
    static void record(String group,String input,boolean ok,String detail){if(ok)pass++;else fail++;System.out.println((ok?"PASS":"FAIL")+"\t"+group+"\t"+input.replace("\n","\\n")+"\t"+detail);}
    public static void main(String[] a){
        System.out.println("# TimePrice R2 independent extended boundary probe");
        String P="positive-regression";
        for(String s:List.of("¥680","到手价¥680","活动价¥680","¥12.34","¥12.99","¥0.01","¥1,234","¥12,345","¥123,456","¥1,234.56","¥1234.56","680.00元","￥1,299.50","券后价¥199.90","优惠价¥199","特价￥88.50","券后680元")) expectPrice(P,s,s.contains("199.90")?199.90:s.contains("199")?199.0:s.contains("88.50")?88.50:s.contains("1,234.56")?1234.56:s.contains("1234.56")?1234.56:s.contains("1,299.50")?1299.5:s.contains("1,234")?1234.0:s.contains("12,345")?12345.0:s.contains("123,456")?123456.0:s.contains("12.34")?12.34:s.contains("12.99")?12.99:s.contains("0.01")?0.01:680.0);
        String M="negative-only-affects-own-amount";
        expectPrice(M,"¥680 立减 -¥50",680); expectPrice(M,"到手价¥680 优惠¥50",680); expectPrice(M,"活动价¥699 优惠券¥50",699); expectPrice(M,"原价¥800 到手价¥680 运费¥12 优惠券¥50",680); expectPrice(M,"¥680 省680元",680); expectPrice(M,"原价¥800 优惠券¥50 到手价¥680",680); expectPrice(M,"¥680 优惠 -¥50",680); expectPrice(M,"原价¥800 优惠价¥680",680);
        String N="discount-not-positive";
        for(String s:List.of("-¥50","−¥50","－¥50","–¥50","—¥50","+¥50","-680元","-￥50","优惠 -¥50","省680元","省了680元","优惠680元","立省680元","立减680元","直降680元","返现680元","满300元减50元","定金¥50","月供¥30","原价¥680","划线价¥680","参考价¥680","优惠券¥50","运费¥12","已售680件")) expectNoPrice(N,s);
        String B="strict-malformed-token";
        for(String s:List.of("¥12.345","¥12.999","¥1,23","¥680.000","¥1,23.45","¥12,3456","12.345元","¥12.","¥.50","¥1,234.567","¥12,34.56","¥1,2345.67","¥0","¥0.00","¥1234,567.89","¥12,34元")) expectNoPrice(B,s);
        String C="multiple-candidates";
        expectType(C,"到手价¥680 / 活动价¥699",PriceOutcomeType.UNCERTAIN,parse(b("到手价¥680"),b("活动价¥699",100,820,500,890)));
        expectType(C,"到手价¥680 / 优惠价¥699",PriceOutcomeType.UNCERTAIN,parse(b("到手价¥680"),b("优惠价¥699",100,820,500,890)));
        PriceOutcome origDeal=parse(b("原价¥800"),b("到手价¥680",100,820,500,890)); boolean od=origDeal.getType()==PriceOutcomeType.PRICE&&origDeal.getPrice()==680; record(C,"原价¥800 / 到手价¥680",od,"expected PRICE680 actual "+origDeal.getType()+":"+origDeal.getPrice());
        expectType(C,"¥680 / ¥699",PriceOutcomeType.UNCERTAIN,parse(b("¥680"),b("¥699",600,820,850,890)));
        expectType(C,"原价¥800 / 运费¥12 / 优惠券¥50",PriceOutcomeType.NO_PRICE,parse(b("原价¥800"),b("运费¥12",100,820,500,890),b("优惠券¥50",100,940,500,1010)));
        String E="overfit-exploration";
        for(String s:List.of("优惠了680元","优惠金额680元","减免680元","原价只需680元")) expectNoPrice(E,s);
        for(String s:List.of("原价只要680元","原价仅需680元")) expectNoPrice(E,s);
        expectPrice(E,"到手价¥680, 运费¥12",680); expectPrice(E,"活动价¥699, 包邮",699); expectPrice(E,"¥680, 优惠券¥50",680);
        System.out.println("# SUMMARY pass="+pass+" fail="+fail);
        if(fail>0)System.exit(1);
    }
}
