package br.com.atlaz.auto;

import java.util.*;

/** Standalone tests: no Android, adapter, ECU or external dependencies. */
public final class LiveObdSelfTest {
    private static int checks;
    private static void check(boolean condition,String message) { checks++; if(!condition) throw new AssertionError(message); }
    private static void state(String raw,int pid,int length,LiveObd.State s) { check(LiveObd.parse(raw,pid,length).state==s,raw+" expected "+s); }
    private static String mask(int base,int... pids) {
        long bits=0; for(int pid:pids) bits|=1L<<(32-(pid-base));
        return String.format(Locale.ROOT,"41%02X%08X>",base,bits);
    }
    private static LiveObd.Reading find(List<LiveObd.Reading> xs,String pid) { return xs.stream().filter(x->x.pid.equals(pid)).findFirst().orElseThrow(); }
    private static void val(List<LiveObd.Reading> x,String pid,double value) { LiveObd.Reading r=find(x,pid); check(r.state==LiveObd.State.OK && r.value!=null && Math.abs(r.value-value)<0.00001,pid+" expected "+value+" got "+r.display()); }
    private static final class Fake implements LiveObd.Transport {
        final Map<String,String> responses=new HashMap<>(); final List<String> sent=new ArrayList<>();
        public String request(String c) { sent.add(c); check(c.matches("01[0-9A-F]{2}"),"read-only command"); return responses.getOrDefault(c,"NO DATA>"); }
    }
    public static void main(String[] args) throws Exception {
        state("01 0C\rSEARCHING...\r41 0C 1A F8\r>",12,2,LiveObd.State.OK);
        state("410C1AF8>",12,2,LiveObd.State.OK);
        state("410C0000>",12,2,LiveObd.State.OK);
        state("NO DATA>",12,2,LiveObd.State.NO_DATA);
        state("410C1A",12,2,LiveObd.State.TIMEOUT);
        state("410C1A>",12,2,LiveObd.State.INVALID);
        state("410C1ZFF>",12,2,LiveObd.State.INVALID);
        state("7E804410C1AF8>",12,2,LiveObd.State.INVALID);
        state("410C1AF8410C1AF8>",12,2,LiveObd.State.INVALID);
        state("410C1AF8\r410C1AF8>",12,2,LiveObd.State.AMBIGUOUS);
        state("410C1AF8\rNO DATA>",12,2,LiveObd.State.AMBIGUOUS);
        state("7F0112>",12,2,LiveObd.State.ADAPTER_ERROR);
        state("UNABLE TO CONNECT>",12,2,LiveObd.State.ADAPTER_ERROR);
        state("410D28>",12,2,LiveObd.State.INVALID);
        Fake f=new Fake();
        f.responses.put("0100",mask(0,3,4,5,6,7,11,12,13,14,15,32));
        f.responses.put("0120",mask(32,0x23,0x24,0x33,0x34,0x40));
        f.responses.put("0140",mask(64,0x44,0x4F,0x52));
        f.responses.put("014F","414F00000000>");
        f.responses.put("0103","41030200>"); f.responses.put("0104","410480>");
        f.responses.put("0105","410582>"); f.responses.put("0106","410690>");
        f.responses.put("0107","410770>"); f.responses.put("010B","410B64>");
        f.responses.put("010C","410C1AF8>"); f.responses.put("010D","410D00>");
        f.responses.put("010E","410E90>"); f.responses.put("010F","410F41>");
        f.responses.put("0123","412303E8>"); f.responses.put("0133","413364>");
        f.responses.put("0144","41448000>"); f.responses.put("0124","412480000000>");
        f.responses.put("0134","413480008000>"); f.responses.put("0152","415280>");
        List<LiveObd.Reading> x=new LiveObd.Session(f).snapshot();
        check(find(x,"03").detail.contains("fechada"),"closed loop");
        val(x,"04",128*100.0/255); val(x,"05",90); val(x,"06",12.5); val(x,"07",-12.5);
        val(x,"0B",100); val(x,"0C",1726); val(x,"0D",0); val(x,"0E",8); val(x,"0F",25);
        val(x,"23",10000); val(x,"33",100); val(x,"44",1); val(x,"24",1); val(x,"34",1); val(x,"52",128*100.0/255);
        f.responses.put("014F","414F04000032>");
        x=new LiveObd.Session(f).snapshot(); val(x,"44",32768*4.0/65535); val(x,"0B",100*500.0/255);
        f.responses.put("014F","NO DATA>"); x=new LiveObd.Session(f).snapshot();
        check(find(x,"44").state==LiveObd.State.UNKNOWN_SCALE,"missing 4F scale");
        check(find(x,"0B").state==LiveObd.State.UNKNOWN_SCALE,"missing MAP scale");
        val(x,"06",12.5);
        f.responses.put("0140",mask(64,0x44,0x52)); f.sent.clear(); x=new LiveObd.Session(f).snapshot();
        val(x,"44",1); check(!f.sent.contains("014F"),"unsupported 4F not queried");
        Fake sparse=new Fake(); sparse.responses.put("0100",mask(0,0x0C)); sparse.responses.put("010C","410C0000>");
        x=new LiveObd.Session(sparse).snapshot(); val(x,"0C",0);
        check(find(x,"52").state==LiveObd.State.UNSUPPORTED,"ethanol unsupported");
        check(sparse.sent.equals(Arrays.asList("0100","010C")),"no unsupported queries");
        Fake missing=new Fake(); x=new LiveObd.Session(missing).snapshot();
        check(missing.sent.equals(Collections.singletonList("0100")),"unknown mask prevents reads");
        check(find(x,"0C").state==LiveObd.State.UNKNOWN_SUPPORT,"unknown mask not zero");
        System.out.println("PASS: "+checks+" checks (parser, simulation, read-only allowlist, scaling and missing support)");
    }
}
