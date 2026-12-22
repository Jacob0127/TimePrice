import com.timeprice.app.domain.parser.*;
import java.util.*;

public class AdversarialProbe {
    static OcrBlock b(String text) { return new OcrBlock(text, new Bounds(100,700,800,770)); }
    static OcrBlock b(String text,int l,int t,int r,int bot) { return new OcrBlock(text,new Bounds(l,t,r,bot)); }
    static PriceOutcome p(OcrBlock... b) { return PriceParser.INSTANCE.parse(List.of(b),1080,2400,null); }
    static void row(String id,String input,PriceOutcome o) { System.out.println(id+"\t"+input.replace("\n","\\n")+"\t=>\t"+o.getType()+"\tprice="+o.getPrice()+"\tscore="+o.getScore()+"\traw="+o.getRawText()); }
    public static void main(String[] a) {
        System.out.println("# Independent parser adversarial probe (frozen compiled classes)");
        for(String s:List.of("到手价¥680 运费¥12","¥680 已售1000+","¥680 优惠券¥50","¥680 领券","¥680 满300减50","¥680 包邮")) row("valid-price-with-negative-suffix",s,p(b(s)));
        row("same-page-separate-blocks","到手价¥680 / 运费¥12",p(b("到手价¥680",100,700,480,770),b("运费¥12",100,800,350,860)));
        for(String s:List.of("-¥50","-￥50","优惠 -¥50","-680元","省680元","优惠680元","立减680元")) row("discount-not-price",s,p(b(s)));
        for(String s:List.of("¥12.345","¥12.999","¥1,23","¥680.000")) row("numeric-token-boundary",s,p(b(s)));
        row("main-call-and-clipped-higher","¥680",p(b("¥680",100,700,330,770),b("¥699",600,700,830,770)));
        row("last-year-statusbar","时间 2026:12 电量 88%",p(b("时间 2026:12 电量 88%",40,20,500,70)));
    }
}
