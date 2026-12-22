import com.timeprice.app.domain.history.HistoryWriteGate;
import com.timeprice.app.recognition.*;
import java.util.*;

/** R4 independent small probes for pure state components introduced for BUG-D-206. Not a device run. */
public class R4StateProbe {
    static int pass, fail;
    static void check(String id, boolean ok, String detail){if(ok)pass++;else fail++;System.out.println((ok?"PASS":"FAIL")+"\t"+id+"\t"+detail);}
    public static void main(String[] args){
        HistoryWriteGate g=new HistoryWriteGate();
        boolean a1=g.shouldRecord(0,"price:680|保温杯"),a2=g.shouldRecord(0,"price:680|保温杯"),a3=g.shouldRecord(0,"price:680|保温杯");
        check("gate-first-allowed",a1&&!a2&&!a3,"revision0 identityA -> "+a1+","+a2+","+a3);
        boolean b=g.shouldRecord(0,"price:520|保温杯"),b2=g.shouldRecord(0,"price:520|保温杯");
        check("gate-identity-change-allowed-once",b&&!b2,"same revision new identity -> "+b+","+b2);
        boolean r=g.shouldRecord(1,"price:520|保温杯"),r2=g.shouldRecord(1,"price:520|保温杯");
        check("gate-major-revision-change-allowed-once",r&&!r2,"new revision same identity -> "+r+","+r2);
        g.reset(); boolean afterReset=g.shouldRecord(1,"price:520|保温杯");
        check("gate-reset-reopens",afterReset,"reset then same pair -> "+afterReset);
        HistoryWriteGate toggle=new HistoryWriteGate(); boolean t1=toggle.shouldRecord(0,"A"),t2=toggle.shouldRecord(0,"B"),t3=toggle.shouldRecord(0,"A");
        check("gate-changed-identity-reopens",t1&&t2&&t3,"same revision A,B,A -> "+t1+","+t2+","+t3);

        LockStateTracker l=new LockStateTracker();
        check("lock-initial-clear",l.snapshot().getInteractive()&&!l.snapshot().getLocked()&&!l.isBlocked(),l.snapshot().toString());
        DeviceLockState off=l.onScreenOff(); check("lock-screen-off-blocks",!off.getInteractive()&&off.getLocked()&&off.getBlocksRecognition(),off.toString());
        DeviceLockState on=l.onScreenOn(); check("lock-screen-on-keeps-locked",on.getInteractive()&&on.getLocked()&&on.getBlocksRecognition(),on.toString());
        DeviceLockState present=l.onUserPresent(); check("lock-user-present-clears",present.getInteractive()&&!present.getLocked()&&!present.getBlocksRecognition(),present.toString());
        DeviceLockState sys=l.updateFromSystem(new DeviceLockState(false,false)); check("lock-system-probe-wins",!sys.getInteractive()&&sys.getBlocksRecognition(),sys.toString());

        ProtectedFrameDetector d=new ProtectedFrameDetector(); int[] black=new int[48*72],bright=new int[48*72],darkUi=new int[48*72]; Arrays.fill(black,0);Arrays.fill(bright,255);Arrays.fill(darkUi,20);
        ProtectedFrameAssessment p1=d.observe(black),p2=d.observe(black),p3=d.observe(black),br=d.observe(bright),reset=d.observe(black),du=d.observe(darkUi);
        check("protected-three-black-frames-stop",p1.getSuspicious()&&!p1.getShouldStop()&&p2.getConsecutive()==2&&!p2.getShouldStop()&&p3.getConsecutive()==3&&p3.getShouldStop(),"black sequence="+p1.getConsecutive()+","+p2.getConsecutive()+","+p3.getConsecutive()+" stop="+p1.getShouldStop()+","+p2.getShouldStop()+","+p3.getShouldStop());
        check("protected-bright-resets",!br.getSuspicious()&&br.getConsecutive()==0&&reset.getConsecutive()==1,"bright suspicious="+br.getSuspicious()+" consecutive="+br.getConsecutive()+" nextBlack="+reset.getConsecutive());
        check("protected-normal-dark-ui-not-black",!du.getSuspicious()&&du.getInformation().getMeanLuma()==20.0,"darkUi mean="+du.getInformation().getMeanLuma()+" suspicious="+du.getSuspicious());

        LumaChangeDetector c=new LumaChangeDetector(48,72); int[] base=new int[48*72];Arrays.fill(base,100); ScreenChangeDetails first=c.observeDetailed(base),same=c.observeDetailed(base); int[] minor=base.clone();minor[1000]=230; ScreenChangeDetails small=c.observeDetailed(minor); int[] major=minor.clone();for(int i=0;i<major.length/2;i++)major[i]=190; ScreenChangeDetails big=c.observeDetailed(major);
        check("luma-first-same-not-major",first.getChange()==ScreenChange.FIRST&&!first.getMajorPageChange()&&same.getChange()==ScreenChange.SAME&&!same.getMajorPageChange(),"first="+first+" same="+same);
        check("luma-minor-change-not-major",small.getChange()==ScreenChange.CHANGED&&!small.getMajorPageChange(),small.toString());
        check("luma-large-layout-change-major",big.getChange()==ScreenChange.CHANGED&&big.getMajorPageChange(),big.toString());
        System.out.println("# SUMMARY pass="+pass+" fail="+fail);
    }
}
