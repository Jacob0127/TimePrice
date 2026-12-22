import com.timeprice.app.domain.calculator.SettingsValidator;
import com.timeprice.app.domain.calculator.WorkTimeCalculator;
import com.timeprice.app.domain.calculator.WorkTimeResult;
import com.timeprice.app.domain.model.*;
import com.timeprice.app.domain.parser.*;
import com.timeprice.app.recognition.LumaChangeDetector;
import com.timeprice.app.recognition.ScreenChange;

import java.util.*;

/** Independent black-box harness. Uses frozen candidate compiled classes; expectations are hand-derived. */
public class FunctionalHarness {
    static int pass, fail;
    static final List<String> failures = new ArrayList<>();

    static void check(String id, boolean ok, String detail) {
        if (ok) pass++; else { fail++; failures.add(id + ": " + detail); }
        System.out.println(id + "\t" + (ok ? "PASS" : "FAIL") + "\t" + detail.replace('\n',' ').replace('\t',' '));
    }
    static SettingsDraft draft(CalculationMode mode, String salary, String hourly, String hours, WorkSchedule sched, String days) {
        return new SettingsDraft(mode, salary, hourly, hours, sched, days);
    }
    static SettingsValidation valid(CalculationMode mode, String salary, String hourly, String hours, WorkSchedule sched, String days) {
        return SettingsValidator.INSTANCE.validate(draft(mode,salary,hourly,hours,sched,days), null);
    }
    static UserSettings user(Double salary, double hours, double days, double rate, CalculationMode mode) {
        return new UserSettings(salary,hours,days,rate,WorkSchedule.DOUBLE_WEEKEND,mode,"CNY",true);
    }
    static OcrBlock b(String text) { return new OcrBlock(text,new Bounds(100,700,480,770)); }
    static OcrBlock b(String text,int left,int top,int right,int bottom) { return new OcrBlock(text,new Bounds(left,top,right,bottom)); }
    static PriceOutcome parse(OcrBlock... blocks) { return PriceParser.INSTANCE.parse(List.of(blocks),1080,2400,null); }
    static PriceOutcome parseOverlay(Bounds overlay,OcrBlock... blocks) { return PriceParser.INSTANCE.parse(List.of(blocks),1080,2400,overlay); }
    static PriceOutcome price(double p) { return new PriceOutcome(PriceOutcomeType.PRICE,p,0,null,"",""); }
    static PriceOutcome unknown() { return new PriceOutcome(PriceOutcomeType.NO_PRICE,null,0,null,"",""); }
    static PriceOutcome uncertain() { return new PriceOutcome(PriceOutcomeType.UNCERTAIN,null,0,null,"",""); }
    static boolean near(double a,double e,double eps){ return Double.isFinite(a) && Math.abs(a-e)<=eps; }
    static boolean no(double v,double eps){return near(v,0,eps);}

    public static void main(String[] args) {
        System.out.println("# TimePrice independent functional harness");
        validation(); calculation(); schedules(); parser(); debouncer(); luma();
        System.out.println("# SUMMARY pass="+pass+" fail="+fail);
        for(String f:failures) System.out.println("# FAILURE "+f);
        if(fail>0) System.exit(1);
    }

    static void validation() {
        try {
            SettingsValidation r=valid(CalculationMode.MONTHLY,"","","",null,"");
            check("F-VALID-002", !r.isValid() && r.getErrors().keySet().containsAll(Set.of(SettingsField.MONTHLY_SALARY,SettingsField.DAILY_HOURS,SettingsField.SCHEDULE,SettingsField.MONTHLY_DAYS)), "empty required fields -> "+r.getErrors());
        } catch(Throwable t){check("F-VALID-002",false,"threw "+t);}
        List<String> badSalary=List.of("0","-1"), badHours=List.of("0","-0.5"), badDays=List.of("0","-1");
        List<String> failures=new ArrayList<>();
        for(String x:badSalary){boolean ok=!valid(CalculationMode.MONTHLY,x,"","8",WorkSchedule.DOUBLE_WEEKEND,"22").isValid(); if(!ok)failures.add("salary="+x);}
        for(String x:badHours){boolean ok=!valid(CalculationMode.MONTHLY,"12000","",x,WorkSchedule.DOUBLE_WEEKEND,"22").isValid(); if(!ok)failures.add("hours="+x);}
        for(String x:badDays){boolean ok=!valid(CalculationMode.MONTHLY,"12000","","8",WorkSchedule.DOUBLE_WEEKEND,x).isValid(); if(!ok)failures.add("days="+x);}
        check("F-VALID-003",failures.isEmpty(),"invalid numeric values accepted: "+failures);
        List<String> invalids=List.of("abc","12abc","NaN","Infinity","-","...","1e309","");
        failures.clear();
        for(String x:invalids){ if(valid(CalculationMode.MONTHLY,x,"","8",WorkSchedule.DOUBLE_WEEKEND,"22").isValid())failures.add(x); }
        for(String x:invalids){ if(valid(CalculationMode.MONTHLY,"12000","",x,WorkSchedule.DOUBLE_WEEKEND,"22").isValid())failures.add("hours:"+x); }
        for(String x:invalids){ if(valid(CalculationMode.MONTHLY,"12000","","8",WorkSchedule.DOUBLE_WEEKEND,x).isValid())failures.add("days:"+x); }
        check("F-VALID-004",failures.isEmpty(),"malformed values accepted: "+failures);
        failures.clear();
        for(String x:List.of("0.5","22.5","7.75","22.50"," 22.50 ")){ if(!valid(CalculationMode.MONTHLY,"12000","",x,WorkSchedule.DOUBLE_WEEKEND,"22").isValid())failures.add("hours="+x); }
        for(String x:List.of("0.5","22.5","22.75","22，5")){ if(!valid(CalculationMode.MONTHLY,"12000","","8",WorkSchedule.DOUBLE_WEEKEND,x).isValid())failures.add("days="+x); }
        for(String x:List.of("0.5","68.18","1e3")){ if(!valid(CalculationMode.HOURLY,"",x,"8",WorkSchedule.DOUBLE_WEEKEND,"22").isValid())failures.add("rate="+x); }
        // Evaluate unspecified but handled formats consistently and visibly record them.
        boolean exp=valid(CalculationMode.HOURLY,"","1e1","8",WorkSchedule.DOUBLE_WEEKEND,"22").isValid();
        check("F-VALID-005",failures.isEmpty() && exp,"accepted positive finite decimals incl. comma/whitespace; scientific 1e1 accepted="+exp+"; rejected="+failures);
        SettingsValidation base=valid(CalculationMode.MONTHLY,"12000","","8",WorkSchedule.DOUBLE_WEEKEND,"22");
        SettingsValidation bad=valid(CalculationMode.MONTHLY,"-1","","8",WorkSchedule.DOUBLE_WEEKEND,"22");
        check("F-VALID-006",base.isValid() && !bad.isValid() && base.getSettings().getMonthlySalary()==12000.0,"validator bad result has no replacement settings; immutable base remains 12000. UI persistence checked separately");
        SettingsValidation hourly=valid(CalculationMode.HOURLY,"","88.5","8",WorkSchedule.DOUBLE_WEEKEND,"18");
        SettingsValidation hourlyBad=valid(CalculationMode.HOURLY,"12000","0","8",WorkSchedule.DOUBLE_WEEKEND,"18");
        SettingsValidation hourlyNoSched=valid(CalculationMode.HOURLY,"","88.5","8",null,"18");
        check("F-VALID-009",hourly.isValid() && hourly.getSettings().getHourlyRate()==88.5 && hourly.getSettings().getMonthlySalary()==null && !hourlyBad.isValid() && !hourlyNoSched.isValid(),"hourly direct accepted without salary; zero rate/schedule missing rejected");
    }

    static void calculation() {
        try {
            UserSettings s=valid(CalculationMode.MONTHLY,"12000","","8",WorkSchedule.DOUBLE_WEEKEND,"22").getSettings();
            WorkTimeResult r=WorkTimeCalculator.INSTANCE.calculate(680,s);
            check("F-CALC-001",near(s.getHourlyRate(),68.1818181818,1e-8)&&near(r.getRawMinutes(),598.4,1e-8)&&r.getRoundedMinutes()==598&&WorkTimeCalculator.INSTANCE.formatHourly(s.getHourlyRate()).equals("¥68.18")&&WorkTimeCalculator.INSTANCE.formatDuration(r.getRoundedMinutes()).equals("约 9 小时 58 分钟")&&WorkTimeCalculator.INSTANCE.formatWorkDays(r.getWorkDays()).equals("约 1.25 个工作日"),"rate="+s.getHourlyRate()+" rawMin="+r.getRawMinutes()+" display="+WorkTimeCalculator.INSTANCE.formatDuration(r.getRoundedMinutes())+" days="+WorkTimeCalculator.INSTANCE.formatWorkDays(r.getWorkDays()));
            WorkTimeResult r2=WorkTimeCalculator.INSTANCE.calculate(100,s);
            check("F-CALC-002",near(r2.getRawMinutes(),88,1e-8)&&r2.getRoundedMinutes()==88&&WorkTimeCalculator.INSTANCE.formatDuration(r2.getRoundedMinutes()).equals("约 1 小时 28 分钟")&&WorkTimeCalculator.INSTANCE.formatWorkDays(r2.getWorkDays()).equals("约 0.18 个工作日"),"raw="+r2.getRawMinutes()+" display="+WorkTimeCalculator.INSTANCE.formatDuration(r2.getRoundedMinutes())+" days="+WorkTimeCalculator.INSTANCE.formatWorkDays(r2.getWorkDays()));
            UserSettings s3=valid(CalculationMode.MONTHLY,"9876.54","", "7.75",WorkSchedule.DOUBLE_WEEKEND,"21.5").getSettings();
            WorkTimeResult r3=WorkTimeCalculator.INSTANCE.calculate(520.25,s3);
            String hour3=WorkTimeCalculator.INSTANCE.formatHourly(s3.getHourlyRate()), dur3=WorkTimeCalculator.INSTANCE.formatDuration(r3.getRoundedMinutes()), day3=WorkTimeCalculator.INSTANCE.formatWorkDays(r3.getWorkDays());
            check("F-CALC-003",near(s3.getHourlyRate(),9876.54/(21.5*7.75),1e-10)&&near(r3.getRawMinutes(),520.25/(9876.54/(21.5*7.75))*60,1e-8)&&r3.getRoundedMinutes()==527&&hour3.equals("¥59.27")&&dur3.equals("约 8 小时 47 分钟")&&day3.equals("约 1.13 个工作日"),"hourly="+hour3+" minutes="+r3.getRawMinutes()+" display="+dur3+" days="+day3);
            UserSettings s4=valid(CalculationMode.HOURLY,"99999","85.5","7.5",WorkSchedule.DOUBLE_WEEKEND,"20.5").getSettings();
            WorkTimeResult r4=WorkTimeCalculator.INSTANCE.calculate(342,s4);
            UserSettings s4b=new UserSettings(1.0,7.5,20.5,s4.getHourlyRate(),WorkSchedule.SINGLE_DAY_OFF,CalculationMode.HOURLY,"CNY",true);
            WorkTimeResult r4b=WorkTimeCalculator.INSTANCE.calculate(342,s4b);
            check("F-CALC-004",s4.getHourlyRate()==85.5&&r4.getRoundedMinutes()==240&&WorkTimeCalculator.INSTANCE.formatHourly(s4.getHourlyRate()).equals("¥85.50")&&WorkTimeCalculator.INSTANCE.formatWorkDays(r4.getWorkDays()).equals("约 0.53 个工作日")&&r4b.getRoundedMinutes()==240&&near(r4.getWorkDays(),4.0/7.5,1e-9),"rate="+s4.getHourlyRate()+" minutes="+r4.getRoundedMinutes()+" days="+r4.getWorkDays()+" salary-changed still="+r4b.getRoundedMinutes());
            UserSettings b=user(null,8,22,60,CalculationMode.HOURLY);
            String d59=WorkTimeCalculator.INSTANCE.formatDuration(WorkTimeCalculator.INSTANCE.calculate(59,b).getRoundedMinutes());
            String d60=WorkTimeCalculator.INSTANCE.formatDuration(WorkTimeCalculator.INSTANCE.calculate(60,b).getRoundedMinutes());
            String d90=WorkTimeCalculator.INSTANCE.formatDuration(WorkTimeCalculator.INSTANCE.calculate(90,b).getRoundedMinutes());
            String d1440=WorkTimeCalculator.INSTANCE.formatDuration(WorkTimeCalculator.INSTANCE.calculate(1440,b).getRoundedMinutes());
            WorkTimeResult r1441=WorkTimeCalculator.INSTANCE.calculate(1441,b);
            String d1441=WorkTimeCalculator.INSTANCE.formatDuration(r1441.getRoundedMinutes());
            String wd1441=WorkTimeCalculator.INSTANCE.formatWorkDays(r1441.getWorkDays());
            boolean b5=d59.equals("约 59 分钟")&&d60.equals("约 1 小时")&&d90.equals("约 1 小时 30 分钟")&&d1440.equals("约 24 小时")&&d1441.equals("约 24 小时 1 分钟")&&wd1441.equals("约 3 个工作日")&&r1441.getExceedsOneDay();
            check("F-CALC-005",b5,"actual display: 59min="+d59+" / 60min="+d60+" / 90min="+d90+" / 1440min="+d1440+" / 1441min="+d1441+" / workdays="+wd1441+". PASS semantic: exact integer units omit zero-minute/zero-fraction zeros (not literal '0 分钟'/'3.00').");
            WorkTimeResult rr10=WorkTimeCalculator.INSTANCE.calculate(10,user(null,8,22,68.18,CalculationMode.HOURLY));
            WorkTimeResult rr1=WorkTimeCalculator.INSTANCE.calculate(1,user(null,8,22,68.18,CalculationMode.HOURLY));
            WorkTimeResult rr04=WorkTimeCalculator.INSTANCE.calculate(0.4,user(null,8,22,68.18,CalculationMode.HOURLY));
            check("F-CALC-006",near(rr10.getRawMinutes(),8.800235,1e-6)&&rr10.getRoundedMinutes()==9&&WorkTimeCalculator.INSTANCE.formatDuration(rr10.getRoundedMinutes()).equals("约 9 分钟")&&rr1.getRoundedMinutes()==1&&rr04.getRoundedMinutes()==0&&WorkTimeCalculator.INSTANCE.formatDuration(0).equals("不足 1 分钟"),"price10 rawMin="+rr10.getRawMinutes()+" -> "+WorkTimeCalculator.INSTANCE.formatDuration(rr10.getRoundedMinutes())+"; price1="+WorkTimeCalculator.INSTANCE.formatDuration(rr1.getRoundedMinutes())+"; price0.4="+WorkTimeCalculator.INSTANCE.formatDuration(rr04.getRoundedMinutes()));
            WorkTimeResult huge=WorkTimeCalculator.INSTANCE.calculate(1e9,user(null,8,22,1e9,CalculationMode.HOURLY));
            WorkTimeResult fp=WorkTimeCalculator.INSTANCE.calculate(0.30000000000000004,user(null,8,22,60,CalculationMode.HOURLY));
            check("F-CALC-007",huge.getRoundedMinutes()==60&&Double.isFinite(huge.getRawMinutes())&&Double.isFinite(huge.getWorkDays())&&WorkTimeCalculator.INSTANCE.formatDuration(huge.getRoundedMinutes()).equals("约 1 小时")&&Double.isFinite(fp.getRawMinutes())&&Double.isFinite(fp.getWorkDays())&&fp.getRoundedMinutes()==0,"large: raw="+huge.getRawMinutes()+" display="+WorkTimeCalculator.INSTANCE.formatDuration(huge.getRoundedMinutes())+"; binary-sum price rawMin="+fp.getRawMinutes()+" display="+WorkTimeCalculator.INSTANCE.formatDuration(fp.getRoundedMinutes()));
        } catch(Throwable t){check("F-CALC-004",false,"threw "+t);}
    }

    static void schedules() {
        try {
            List<String> labels=new ArrayList<>(); for(WorkSchedule s:WorkSchedule.values()) labels.add(s.getLabel());
            check("F-SCHED-001",labels.equals(List.of("双休","单休","大小周","上四休三","自定义")),"persisted enum values="+Arrays.toString(WorkSchedule.values())+" labels="+labels);
            UserSettings s=valid(CalculationMode.MONTHLY,"12000","","8",WorkSchedule.DOUBLE_WEEKEND,"19.5").getSettings();
            double expectedRate=12000/(19.5*8);
            check("F-SCHED-002",s.getMonthlyWorkDays()==19.5&&near(s.getHourlyRate(),expectedRate,1e-9)&&WorkSchedule.valueOf("DOUBLE_WEEKEND")==WorkSchedule.DOUBLE_WEEKEND,"days="+s.getMonthlyWorkDays()+" hourly="+s.getHourlyRate());
            List<String> bad=new ArrayList<>();
            for(Object[] pair:new Object[][]{{WorkSchedule.SINGLE_DAY_OFF,"23"},{WorkSchedule.ALTERNATING_WEEK,"24"},{WorkSchedule.FOUR_ON_THREE_OFF,"17"},{WorkSchedule.CUSTOM,"18.25"}}){WorkSchedule sc=(WorkSchedule)pair[0]; double d=Double.parseDouble((String)pair[1]);UserSettings x=valid(CalculationMode.MONTHLY,"12000","","8",sc,(String)pair[1]).getSettings(); if(x==null||x.getMonthlyWorkDays()!=d||!near(x.getHourlyRate(),12000/(d*8),1e-9))bad.add(sc+"="+pair[1]);}
            check("F-SCHED-003",bad.isEmpty(),"override matrix problems="+bad);
            UserSettings c=valid(CalculationMode.MONTHLY,"12000","","8",WorkSchedule.CUSTOM,"22.75").getSettings();
            check("F-SCHED-004",c!=null&&c.getMonthlyWorkDays()==22.75&&near(c.getHourlyRate(),12000/(22.75*8),1e-9),"custom decimal days="+c.getMonthlyWorkDays()+" hourly="+c.getHourlyRate());
            check("F-SCHED-005",WorkSchedule.DOUBLE_WEEKEND.getSuggestedMonthlyDays()!=null&&WorkSchedule.CUSTOM.getSuggestedMonthlyDays()==null&&valid(CalculationMode.MONTHLY,"12000","","8",null,"22").getErrors().containsKey(SettingsField.SCHEDULE),"preset suggestion values separately visible in model; user override wins when entered; UI checked separately");
        } catch(Throwable t){check("F-SCHED-005",false,"threw "+t);}
    }

    static void parser() {
        try {
            List<String> positive=List.of("¥680","￥680","680元","价格：680","到手价：680","活动价：680");
            List<String> bad=new ArrayList<>();
            for(String x:positive){PriceOutcome r=parse(b(x));if(r.getType()!=PriceOutcomeType.PRICE||r.getPrice()==null||r.getPrice()!=680.0)bad.add(x+"=>"+r.getType()+":"+r.getPrice());}
            check("F-PRICE-001",bad.isEmpty(),"six required forms problems="+bad);
            Map<String,Double> decimals=new LinkedHashMap<>();decimals.put("¥59.90",59.90);decimals.put("￥ 88.80",88.80);decimals.put("1299.00元",1299.0);decimals.put("¥1,299.50",1299.50);
            bad.clear();for(var e:decimals.entrySet()){PriceOutcome r=parse(b(e.getKey()));if(r.getType()!=PriceOutcomeType.PRICE||!near(r.getPrice(),e.getValue(),1e-9))bad.add(e.getKey()+"=>"+r.getType()+":"+r.getPrice());}
            check("F-PRICE-002",bad.isEmpty(),"decimal/grouped problems="+bad);
            List<String> original=List.of("原价¥680","划线价 ¥680","市场原价：¥680");
            bad.clear();for(String x:original){PriceOutcome r=parse(b(x));if(r.getType()==PriceOutcomeType.PRICE)bad.add(x+"=>"+r.getPrice());}
            check("F-PRICE-003",bad.isEmpty(),"original/划线 incorrectly accepted="+bad);
            List<String> noise=List.of("运费¥12","优惠券¥50","领券立减20元","满300减50","已售680件","评论680","商品编号680123","状态栏 12:30 电量68%");
            bad.clear();for(String x:noise){PriceOutcome r=parse(b(x));if(r.getType()==PriceOutcomeType.PRICE)bad.add(x+"=>"+r.getPrice());}
            check("F-PRICE-004",bad.isEmpty(),"noise incorrectly accepted="+bad);
            PriceOutcome p5a=parse(b("原价¥800 到手价¥680"));PriceOutcome p5b=parse(b("原价¥900 活动价：¥699"));
            check("F-PRICE-005",p5a.getType()==PriceOutcomeType.PRICE&&p5a.getPrice()==680.0&&p5b.getType()==PriceOutcomeType.PRICE&&p5b.getPrice()==699.0,"combined original+sale => "+p5a.getType()+":"+p5a.getPrice()+" / "+p5b.getType()+":"+p5b.getPrice());
            PriceOutcome p6=parse(b("¥680 运费¥12 优惠券¥50"));
            check("F-PRICE-006",p6.getType()==PriceOutcomeType.PRICE&&p6.getPrice()==680.0,"single OCR line with valid price plus shipping/coupon => "+p6.getType()+":"+p6.getPrice()+" reason="+p6.getReason());
            PriceOutcome p7a=parse(b("¥680",100,700,330,770),b("¥520",600,900,830,950));PriceOutcome p7b=parse(b("¥680 ¥520"));
            check("F-PRICE-007",p7a.getType()==PriceOutcomeType.UNCERTAIN&&p7b.getType()==PriceOutcomeType.UNCERTAIN,"equal candidates separate/same block => "+p7a.getType()+":"+p7a.getPrice()+" / "+p7b.getType()+":"+p7b.getPrice());
            List<String> negatives=List.of("","淘宝 收藏 加入购物车 ￥","2026 商品 100 件 规格 XL","普通文字无价格");
            bad.clear();for(String x:negatives){PriceOutcome r=parse(b(x));if(r.getType()==PriceOutcomeType.PRICE)bad.add(x+"=>"+r.getPrice());}
            check("F-PRICE-008",bad.isEmpty(),"phrase-only incorrectly accepted="+bad);
            List<String> foreign=List.of("$680","US$680","HK$680","680美元");
            bad.clear();for(String x:foreign){PriceOutcome r=parse(b(x));if(r.getType()==PriceOutcomeType.PRICE)bad.add(x+"=>"+r.getPrice());}
            check("F-PRICE-009",bad.isEmpty(),"foreign currencies incorrectly accepted="+bad);
            Map<String,Double> robust=new LinkedHashMap<>();robust.put("¥ 680",680.0);robust.put("到手价 ：\n￥ 680 元",680.0);robust.put("价格¥680.00",680.0);
            bad.clear();for(var e:robust.entrySet()){PriceOutcome r=parse(b(e.getKey()));if(r.getType()!=PriceOutcomeType.PRICE||!near(r.getPrice(),e.getValue(),1e-9))bad.add(e.getKey()+"=>"+r.getType()+":"+r.getPrice());}
            check("F-PRICE-010",bad.isEmpty(),"spaces/newlines/fullwidth problems="+bad);
            PriceOutcome high=parse(b("到手价 ¥680",100,700,480,770),b("¥599",100,900,350,970));
            check("F-PRICE-011",high.getType()==PriceOutcomeType.PRICE&&high.getPrice()==680.0&&high.getScore()>55,"deal score="+high.getScore()+" vs plain lower-evidence candidate=55; selected="+high.getPrice());
            Bounds overlay=new Bounds(500,500,950,850);
            PriceOutcome p12a=parseOverlay(overlay,b("时价 商品价格¥680 需要工作 约9小时58分钟",560,600,900,670),b("到手价 ¥888",100,900,500,970));
            PriceOutcome p12b=parseOverlay(overlay,b("时价 商品价格¥680",560,600,900,670));
            check("F-PRICE-012",p12a.getType()==PriceOutcomeType.PRICE&&p12a.getPrice()==888.0&&p12b.getType()!=PriceOutcomeType.PRICE,"overlay+actual => "+p12a.getType()+":"+p12a.getPrice()+"; overlay only => "+p12b.getType()+":"+p12b.getPrice());
            PriceOutcome p13=parse(b("轻量缓震通勤跑鞋 男女同款",80,420,800,470),b("到手价：¥399",100,700,550,770));
            check("F-PRICE-013",p13.getType()==PriceOutcomeType.PRICE&&p13.getPrice()==399.0&&"轻量缓震通勤跑鞋 男女同款".equals(p13.getProductName()),"name="+p13.getProductName()+" price="+p13.getPrice());
            PriceOutcome neg=parse(b("-¥50"));PriceOutcome over=parse(b("¥12.345"));PriceOutcome zero=parse(b("¥0"));
            check("F-PRICE-014",neg.getType()!=PriceOutcomeType.PRICE&&over.getType()!=PriceOutcomeType.PRICE&&zero.getType()!=PriceOutcomeType.PRICE,"-¥50 => "+neg.getType()+":"+neg.getPrice()+" ; ¥12.345 => "+over.getType()+":"+over.getPrice()+" ; ¥0 => "+zero.getType()+":"+zero.getPrice());
            long start=System.nanoTime();List<OcrBlock> many=new ArrayList<>();for(int i=0;i<1000;i++)many.add(new OcrBlock(i==537?"到手价 ¥249":"普通商品说明第"+i+"行",new Bounds(40,300+(i%25)*60,500,350+(i%25)*60)));
            PriceOutcome stress=PriceParser.INSTANCE.parse(many,1080,2400,null);long ms=(System.nanoTime()-start)/1_000_000;
            PriceOutcome stress2=PriceParser.INSTANCE.parse(many,1080,2400,null);
            check("F-PRICE-015",stress.getType()==PriceOutcomeType.PRICE&&stress.getPrice()==249.0&&ms<5000&&stress.equals(stress2),"1000 mixed blocks selected="+stress.getPrice()+" elapsedMs="+ms+" deterministic="+stress.equals(stress2));
        } catch(Throwable t){check("F-PRICE-015",false,"parser threw "+t);}
    }

    static void debouncer() {
        try{
            PriceDebouncer d=new PriceDebouncer();DebounceUpdate a=d.submit(price(680));DebounceUpdate a2=d.submit(price(680));DebounceUpdate a3=d.submit(price(680));
            check("F-REC-001",a.getCommitted()==null&&a.getPendingConfirmation(),"first A => committed="+a.getCommitted()+" pending="+a.getPendingConfirmation());
            check("F-REC-002",a2.getCommitted()!=null&&a2.getCommitted().getPrice()==680.0&&!a2.getPendingConfirmation(),"second A committed="+(a2.getCommitted()==null?null:a2.getCommitted().getPrice()));
            check("F-REC-016",a3.getCommitted()==null&&!a3.getPendingConfirmation(),"stable third A committed="+a3.getCommitted()+" pending="+a3.getPendingConfirmation());
            d=new PriceDebouncer();boolean seqBad=false;for(double p:new double[]{680,520,680,520})if(d.submit(price(p)).getCommitted()!=null)seqBad=true;
            boolean noKeyAfterAlternating=d.committedKey()==null;
            DebounceUpdate b1=d.submit(price(520)),b2=d.submit(price(520));
            check("F-REC-003",!seqBad&&noKeyAfterAlternating&&b1.getCommitted()!=null&&b1.getCommitted().getPrice()==520&&b2.getCommitted()==null,"A,B,A,B commits none="+(!seqBad)+", committedKey null="+noKeyAfterAlternating+"; next consecutive B commits="+(b1.getCommitted()==null?null:b1.getCommitted().getPrice())+"; immediate repeat commit="+b2.getCommitted());
            d=new PriceDebouncer();d.submit(price(680));d.submit(price(680));DebounceUpdate q=d.submit(price(520)),p=d.submit(price(680));boolean still=d.committedKey()!=null&&d.committedKey().contains("680");
            check("F-REC-004",q.getCommitted()==null&&p.getCommitted()==null&&still,"single Q commit="+q.getCommitted()+" return P commit="+p.getCommitted()+" committedKey="+d.committedKey());
            d=new PriceDebouncer();d.submit(price(680));d.submit(price(680));DebounceUpdate u1=d.submit(unknown()),u2=d.submit(unknown()),q2=d.submit(price(520));
            String uk=u2.getCommitted()==null?null:u2.getCommitted().getType().name();
            check("F-REC-005",u1.getCommitted()==null&&"NO_PRICE".equals(uk)&&q2.getCommitted()==null,"first unknown commit="+u1.getCommitted()+" second unknown commit type="+uk+" next single Q commit="+q2.getCommitted());
            d=new PriceDebouncer();DebounceUpdate uc=d.submit(uncertain());d=new PriceDebouncer();uc=d.submit(uncertain());DebounceUpdate uc2=d.submit(uncertain());
            check("F-REC-014",uc.getCommitted()==null&&uc2.getCommitted()!=null&&uc2.getCommitted().getType()==PriceOutcomeType.UNCERTAIN,"uncertain twice committed type="+(uc2.getCommitted()==null?null:uc2.getCommitted().getType()));
            d=new PriceDebouncer();d.submit(price(199));d.submit(price(199));d.reset();DebounceUpdate n1=d.submit(price(299)),n2=d.submit(price(299));
            check("F-REC-010",n1.getCommitted()==null&&n2.getCommitted()!=null&&n2.getCommitted().getPrice()==299,"reset after confirmed 199; first new null, second new=299");
            boolean deterministic=true;for(int i=0;i<100;i++){PriceDebouncer x=new PriceDebouncer();if(x.submit(price(680)).getCommitted()!=null||x.submit(price(520)).getCommitted()!=null||x.submit(price(680)).getCommitted()!=null||x.submit(price(520)).getCommitted()!=null){deterministic=false;break;}DebounceUpdate y=x.submit(price(520));if(y.getCommitted()==null||y.getCommitted().getPrice()!=520)deterministic=false;}
            check("F-REC-017",deterministic,"100 repeated A,B,A,B sequences produced identical pending/no-commit states and deterministic fifth-sample B commit="+deterministic);
            UserSettings old=user(12000.0,8,22,12000.0/(22*8),CalculationMode.MONTHLY);
            UserSettings changed=user(20000.0,8,22,20000.0/(22*8),CalculationMode.MONTHLY);
            long oldMin=WorkTimeCalculator.INSTANCE.calculate(680,old).getRoundedMinutes(),newMin=WorkTimeCalculator.INSTANCE.calculate(680,changed).getRoundedMinutes();
            check("F-REC-006",oldMin==598&&newMin==359,"same confirmed price680 recalculated on new settings only: old="+oldMin+"min new="+newMin+"min; UI/live service propagation blocked with device");
        }catch(Throwable t){check("F-REC-005",false,"debouncer threw "+t);}
    }

    static void luma(){
        try{LumaChangeDetector d=new LumaChangeDetector(48,72);int[] frame=new int[48*72];Arrays.fill(frame,100);ScreenChange first=d.observe(frame),same=d.observe(frame);frame[700]=230;ScreenChange changed=d.observe(frame);d.reset();ScreenChange reset=d.observe(frame);
            check("F-REC-007",first==ScreenChange.FIRST&&same==ScreenChange.SAME&&changed==ScreenChange.CHANGED&&reset==ScreenChange.FIRST,"Luma FIRST="+first+" SAME="+same+" local pixel changes-mean qualifies="+changed+" reset="+reset+" ; service OCR skip/frequency audited separately");
        }catch(Throwable t){check("F-REC-007",false,"Luma without Android runtime threw "+t);}
    }
}

