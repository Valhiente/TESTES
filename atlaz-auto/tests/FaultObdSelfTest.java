package br.com.atlaz.auto;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class FaultObdSelfTest {
    static int assertions;
    static void check(boolean pass) {
        assertions++;
        if (!pass) throw new AssertionError("assertion " + assertions);
    }
    static void codes(String raw, int mode, FaultObd.State state, String... expected) {
        FaultObd.Codes c = FaultObd.parseCodes(raw, mode);
        check(c.state == state);
        check(c.codes.equals(List.of(expected)));
    }
    static class Sim implements LiveObd.Transport {
        final List<String> sent = new ArrayList<>();
        final Map<String,String> replies;
        Sim(Map<String,String> replies) { this.replies=replies; }
        public String request(String cmd) {
            sent.add(cmd);
            if (!replies.containsKey(cmd)) throw new IllegalStateException("Missing synthetic reply");
            return replies.get(cmd);
        }
    }
    static boolean has(List<String> lines, String part) {
        return lines.stream().anyMatch(x -> x.contains(part));
    }
    public static void main(String[] args) {
        var ok = FaultObd.State.OK;
        var invalid = FaultObd.State.INVALID;
        for(String p: List.of("A6>", "6>", "ATDPN\ra7\r>", "8>", "A9>"))
            check(FaultObd.confirmedCan(p));
        for(String p: List.of("A3>", "A0>", "A>", "A6\rA7>", "A6", "A6>>", "NO DATA>"))
            check(!FaultObd.confirmedCan(p));
        codes("03\r43 01 03 03\r>",3,ok,"P0303");
        codes("47 01 03 53>",7,ok,"P0353");
        codes("4A 02 50 01 C1 23>",10,ok,"C1001","U0123");
        codes("43 01 A2 BC>",3,ok,"B22BC");
        codes("43 00>",3,ok);
        codes("NO DATA>",3,FaultObd.State.NO_DATA);
        codes("43 01 03 03",3,FaultObd.State.INCOMPLETE);
        codes("7F 03 11>",3,FaultObd.State.ERROR);
        codes("43 01 03 03\r43 00>",3,FaultObd.State.AMBIGUOUS);
        codes("43 00\rNO DATA>",3,FaultObd.State.AMBIGUOUS);
        codes("43 01 00 00>",3,invalid);
        codes("43 02 03 03>",3,invalid);
        codes("43 00 00 00>",3,invalid);
        codes("47 01 03 03>",3,invalid);
        codes("43 03 03>",3,invalid);
        codes("43 02 03 03 03 03>",3,invalid);
        codes("007\r0:43 03 01 02 03 04\r1:05 06>",3,FaultObd.State.AMBIGUOUS);
        codes("43 01 GG 03>",3,invalid);
        check(FaultObd.parseFrame("42 02 01 03 03>",2,2).state == invalid);
        check(FaultObd.parseFrame("42 02 00 00 00>",2,2).state == ok);
        check(FaultObd.parseFrame("42 02 00 03>",2,2).state == invalid);
        check(FaultObd.parseFrame("42 0C 00 00 00\r42 0C 00 00 01>",12,2).state == FaultObd.State.AMBIGUOUS);

        var sim = new Sim(Map.ofEntries(
            Map.entry("ATDPN","A6>"),Map.entry("ATCAF1","OK>"),
            Map.entry("03","43 01 03 03>"),Map.entry("07","47 01 03 53>"),Map.entry("0A","4A 00>"),
            Map.entry("020200","42 02 00 03 03>"),
            Map.entry("020000","42 00 00 5E 18 00 00>"),
            Map.entry("020400","42 04 00 80>"),Map.entry("020500","42 05 00 80>"),
            Map.entry("020600","42 06 00 80>"),Map.entry("020700","42 07 00 70>"),
            Map.entry("020C00","42 0C 00 20 80>"),Map.entry("020D00","42 0D 00 00>")));
        List<String> out=FaultObd.capture(sim);
        check(has(out,"Confirmados/armazenados [03]: P0303"));
        check(has(out,"Pendentes [07]: P0353"));
        check(has(out,"Permanentes [0A]: nenhum código"));
        check(has(out,"[02 02 00]: P0303"));
        check(has(out,"50.20 %"));
        check(has(out,"88.00 °C"));
        check(has(out,"0.00 %"));
        check(has(out,"-12.50 %"));
        check(has(out,"2080.00 rpm"));
        check(has(out,"0.00 km/h"));
        check(sim.sent.equals(List.of("ATDPN","ATCAF1","03","07","0A","020200","020000","020400","020500","020600","020700","020C00","020D00")));

        var legacy=new Sim(Map.of("ATDPN","A3>"));
        check(has(FaultObd.capture(legacy),"não confirmado"));
        check(legacy.sent.equals(List.of("ATDPN")));
        var noFormat=new Sim(Map.of("ATDPN","6>","ATCAF1","?>"));
        check(has(FaultObd.capture(noFormat),"formatação"));
        check(noFormat.sent.equals(List.of("ATDPN","ATCAF1")));
        var noFrame=new Sim(Map.of("ATDPN","6>","ATCAF1","OK>","03","43 00>","07","NO DATA>","0A","4A 00>","020200","42 02 00 00 00>"));
        out=FaultObd.capture(noFrame);
        check(has(out,"ausência de quadro"));
        check(has(out,"Pendentes [07]: sem resposta"));
        check(!noFrame.sent.contains("020000"));
        var timeout=new Sim(Map.of("ATDPN","6>","ATCAF1","OK>","03","43 00>"));
        out=FaultObd.capture(timeout);
        check(has(out,"Confirmados/armazenados"));
        check(has(out,"interrompida"));
        check(timeout.sent.equals(List.of("ATDPN","ATCAF1","03","07")));
        var sparse=new Sim(Map.of("ATDPN","6>","ATCAF1","OK>","03","43 00>","07","47 00>","0A","4A 00>",
                "020200","42 02 00 03 03>","020000","42 00 00 40 00 00 00>"));
        out=FaultObd.capture(sparse);
        check(has(out,"não anunciado"));
        check(sparse.sent.size()==7);
        System.out.println("FaultObd: " + assertions + " assertions passed");
    }
}
