import com.timeprice.app.domain.parser.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** R3 independent regression using real OCR rows captured in D-v0.1.1 (not engineer test code). */
public class R3FixtureProbe {
    static int pass, fail;
    static final String ROOT = "D:\\ideaCode\\TimePrice\\docs\\qa\\evidence\\D-v0.1.1\\";
    static void record(String id, boolean ok, String detail){ if(ok)pass++; else fail++; System.out.println((ok?"PASS":"FAIL")+"\t"+id+"\t"+detail); }
    static List<OcrBlock> load(String file) throws IOException {
        List<OcrBlock> out=new ArrayList<>();
        String text=null; int left=0,top=0,right=0,bottom=0;
        for(String line:Files.readAllLines(Paths.get(ROOT+file),StandardCharsets.UTF_8)){
            String t=line.trim();
            if(t.startsWith("\"text\":")){ text=t.substring(t.indexOf(':')+1).trim(); if(text.endsWith(","))text=text.substring(0,text.length()-1); if(text.startsWith("\"")&&text.endsWith("\""))text=text.substring(1,text.length()-1); text=text.replace("\\\"","\"").replace("\\\\","\\"); }
            else if(t.startsWith("\"left\":")){ left=Integer.parseInt(t.substring(t.indexOf(':')+1).replace(",","").trim()); }
            else if(t.startsWith("\"top\":")){ top=Integer.parseInt(t.substring(t.indexOf(':')+1).replace(",","").trim()); }
            else if(t.startsWith("\"right\":")){ right=Integer.parseInt(t.substring(t.indexOf(':')+1).replace(",","").trim()); }
            else if(t.startsWith("\"bottom\":")){ bottom=Integer.parseInt(t.substring(t.indexOf(':')+1).replace(",","").trim()); if(text!=null)out.add(new OcrBlock(text,new Bounds(left,top,right,bottom))); text=null; }
        }
        return out;
    }
    static OcrBlock b(String s,int l,int t,int r,int bot){return new OcrBlock(s,new Bounds(l,t,r,bot));}
    static String desc(PriceOutcome o){return o.getType()+" price="+o.getPrice()+" product="+o.getProductName()+" score="+o.getScore()+" raw="+o.getRawText()+" reason="+o.getReason();}
    public static void main(String[] a)throws Exception{
        System.out.println("# R3 independent parser probe on real OCR rows + membership/original inputs");
        Bounds overlay=new Bounds(0,0,410,330);
        List<OcrBlock> f41=load("41-fixture-680-after15s-ocr.json"), f45=load("45-interference-after14s-ocr.json"), f48=load("48-conflict-running-ocr.json");
        System.out.println("# loaded rows 41="+f41.size()+" 45="+f45.size()+" 48="+f48.size());
        for(int[] dims:new int[][]{{1280,800},{1280,1920}}){int w=dims[0],h=dims[1];
            PriceOutcome o41=PriceParser.INSTANCE.parse(f41,w,h,overlay); PriceOutcome o45=PriceParser.INSTANCE.parse(f45,w,h,overlay); PriceOutcome o48=PriceParser.INSTANCE.parse(f48,w,h,overlay);
            String prefix=w+"x"+h+" ";
            if(w==1280&&h==800){
                record(prefix+"fixture41-realPNG",o41.getType()==PriceOutcomeType.PRICE&&o41.getPrice()!=null&&o41.getPrice()==680.0&&"静音保温杯".equals(o41.getProductName()),desc(o41));
                record(prefix+"fixture45-realPNG",o45.getType()==PriceOutcomeType.PRICE&&o45.getPrice()!=null&&o45.getPrice()==680.0&&"静音保温杯".equals(o45.getProductName()),desc(o45));
                record(prefix+"fixture48-realPNG",o48.getType()==PriceOutcomeType.UNCERTAIN&&o48.getPrice()==null,desc(o48));
            }else{
                System.out.println("OBSERVE\t"+prefix+"fixture41\t"+desc(o41));
                System.out.println("OBSERVE\t"+prefix+"fixture45\t"+desc(o45));
                System.out.println("OBSERVE\t"+prefix+"fixture48\t"+desc(o48));
            }
        }
        // Single membership price: combined block and real-style separate label/value blocks.
        PriceOutcome m1=PriceParser.INSTANCE.parse(List.of(b("会员价：¥168",100,700,800,770)),1080,2400,null);
        record("single-member-combined",m1.getType()==PriceOutcomeType.PRICE&&m1.getPrice()!=null&&m1.getPrice()==168.0,desc(m1));
        PriceOutcome m2=PriceParser.INSTANCE.parse(List.of(b("会员价：",493,449,750,531),b("￥168",554,552,725,618)),1280,800,null);
        record("single-member-separate",m2.getType()==PriceOutcomeType.PRICE&&m2.getPrice()!=null&&m2.getPrice()==168.0,desc(m2));
        PriceOutcome m3=PriceParser.INSTANCE.parse(List.of(b("商品名称：静音保温杯",433,148,804,187),b("会员专享价：￥168",100,300,800,380)),1280,800,null);
        record("single-member-explicit-product",m3.getType()==PriceOutcomeType.PRICE&&m3.getPrice()!=null&&m3.getPrice()==168.0&&"静音保温杯".equals(m3.getProductName()),desc(m3));
        // Original plus explicit deal must still choose the deal, not original.
        PriceOutcome d1=PriceParser.INSTANCE.parse(List.of(b("原价：￥299",431,671,617,711),b("到手价：",498,245,746,320),b("￥680",556,341,721,404),b("商品名称：静音保温杯",433,148,804,187)),1280,800,null);
        record("original-plus-deal-separate",d1.getType()==PriceOutcomeType.PRICE&&d1.getPrice()!=null&&d1.getPrice()==680.0,desc(d1));
        PriceOutcome d2=PriceParser.INSTANCE.parse(List.of(b("原价¥800 到手价¥680",100,700,800,770)),1080,2400,null);
        record("original-plus-deal-same-line",d2.getType()==PriceOutcomeType.PRICE&&d2.getPrice()!=null&&d2.getPrice()==680.0,desc(d2));
        System.out.println("# SUMMARY pass="+pass+" fail="+fail);
    }
}
