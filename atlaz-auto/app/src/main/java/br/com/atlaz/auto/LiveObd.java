package br.com.atlaz.auto;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Mode 01 only; accepts a single complete ELM application payload with headers off. */
public final class LiveObd {
    private LiveObd() {}
    public interface Transport { String request(String command) throws Exception; }
    public enum State { OK, UNSUPPORTED, UNKNOWN_SUPPORT, NO_DATA, TIMEOUT, INVALID, AMBIGUOUS, ADAPTER_ERROR, UNKNOWN_SCALE }
    public static final class Reply {
        public final State state;
        final int[] data;
        Reply(State state, int... data) { this.state = state; this.data = data; }
    }
    public static final class Reading {
        public final String name, unit, pid;
        public final State state;
        public final Double value;
        public final String detail;
        Reading(String name, String unit, String pid, State state, Double value, String detail) {
            this.name=name; this.unit=unit; this.pid=pid; this.state=state; this.value=value; this.detail=detail;
        }
        public String display() {
            String suffix=detail==null?"": " ("+detail+")";
            return name+" [01 "+pid+"]: "+(state==State.OK ? (value==null?detail:String.format(Locale.ROOT,"%.3f %s",value,unit)+suffix) : stateLabel(state));
        }
    }
    private static String stateLabel(State s) {
        switch(s) {
            case UNSUPPORTED: return "não anunciado pela ECU";
            case UNKNOWN_SUPPORT: return "suporte não confirmado";
            case NO_DATA: return "sem dados";
            case TIMEOUT: return "tempo limite / resposta incompleta";
            case AMBIGUOUS: return "respostas múltiplas; origem não identificada";
            case ADAPTER_ERROR: return "erro do adaptador / ECU";
            case UNKNOWN_SCALE: return "escala não confirmada";
            default: return "resposta inválida";
        }
    }
    private static String hex(int pid) { return String.format(Locale.ROOT,"%02X",pid); }
    private static Reply fail(State s) { return new Reply(s); }
    public static Reply parse(String raw, int pid, int length) {
        if(raw==null || !raw.endsWith(">")) return fail(State.TIMEOUT);
        String content=raw.substring(0,raw.length()-1).toUpperCase(Locale.ROOT);
        if(content.indexOf('>')>=0) return fail(State.INVALID);
        String expected="41"+hex(pid), echo="01"+hex(pid);
        List<int[]> matches=new ArrayList<>();
        State failure=null;
        for(String line:content.split("[\\r\\n]+")) {
            String clean=line.trim();
            if(clean.startsWith("SEARCHING...")) clean=clean.substring(12).trim();
            if(clean.isEmpty()) continue;
            String compact=clean.replaceAll("[ \\t]","");
            if(compact.equals(echo)) continue;
            if(compact.equals("NODATA")) { failure=State.NO_DATA; continue; }
            if(compact.startsWith("7F01") || compact.equals("?") || compact.equals("STOPPED") || compact.equals("UNABLETOCONNECT") || compact.contains("ERROR") || compact.equals("BUSINIT:BUSERROR")) { failure=State.ADAPTER_ERROR; continue; }
            if(!compact.matches("[0-9A-F]+") || !compact.startsWith(expected) || compact.length()!=4+2*length) { failure=State.INVALID; continue; }
            int[] data=new int[length];
            for(int i=0;i<length;i++) data[i]=Integer.parseInt(compact.substring(4+2*i,6+2*i),16);
            matches.add(data);
        }
        if(matches.size()>1 || (!matches.isEmpty() && failure!=null)) return fail(State.AMBIGUOUS);
        if(matches.size()==1) return new Reply(State.OK,matches.get(0));
        return fail(failure==null?State.INVALID:failure);
    }
    private static int u16(int[] d) { return 256*d[0]+d[1]; }
    private static boolean bit(int[] d,int offset) { return (d[(offset-1)/8] & (0x80 >>> ((offset-1)%8)))!=0; }
    public static final class Session {
        private final Transport transport;
        private final Reply[] masks=new Reply[3];
        private Reply scaling;
        public Session(Transport transport) { this.transport=transport; }
        // All outgoing diagnostic commands are generated from the fixed call sites below, Mode 01 only.
        private Reply query(int pid,int length) throws Exception { return parse(transport.request("01"+hex(pid)),pid,length); }
        private State support(int pid) {
            int group=(pid-1)/32, offset=(pid-1)%32+1;
            Reply m=masks[group];
            if(m==null) return State.UNKNOWN_SUPPORT;
            if(m.state==State.UNSUPPORTED) return State.UNSUPPORTED;
            if(m.state!=State.OK) return State.UNKNOWN_SUPPORT;
            return bit(m.data,offset)?State.OK:State.UNSUPPORTED;
        }
        private Reply supportedQuery(int pid,int length) throws Exception {
            State s=support(pid); return s==State.OK?query(pid,length):fail(s);
        }
        private void discover() throws Exception {
            masks[0]=query(0,4);
            for(int i=1;i<3;i++) {
                Reply previous=masks[i-1];
                if(previous.state==State.OK && bit(previous.data,32)) masks[i]=query(32*i,4);
                else masks[i]=fail(previous.state==State.OK || previous.state==State.UNSUPPORTED?State.UNSUPPORTED:State.UNKNOWN_SUPPORT);
            }
            scaling=supportedQuery(0x4F,4);
        }
        private boolean scaleKnown() { return scaling.state==State.OK || scaling.state==State.UNSUPPORTED; }
        private double ratio(int[] d) {
            int max=scaling.state==State.OK?scaling.data[0]:0;
            // Standard default 2/65536; custom maximum per J1979-DA 4F A/65535.
            return u16(d)*(max==0?1.0/32768.0:max/65535.0);
        }
        private double map(int[] d) {
            int max=scaling.state==State.OK?scaling.data[3]:0;
            return d[0]*(max==0?1.0:max*10.0/255.0);
        }
        private interface Decoder { double decode(int[] d); }
        private Reading number(int pid,int size,String name,String unit,Decoder decoder,boolean needsScale) throws Exception {
            Reply r=supportedQuery(pid,size);
            if(r.state!=State.OK) return new Reading(name,unit,hex(pid),r.state,null,null);
            if(needsScale && !scaleKnown()) return new Reading(name,unit,hex(pid),State.UNKNOWN_SCALE,null,null);
            return new Reading(name,unit,hex(pid),State.OK,decoder.decode(r.data),null);
        }
        private String loop(int b) {
            switch(b) {
                case 0: return "não informado";
                case 1: return "aberta: temperatura insuficiente";
                case 2: return "fechada: feedback O2";
                case 4: return "aberta: carga ou desaceleração";
                case 8: return "aberta: falha do sistema";
                case 16: return "fechada: falha no feedback";
                default: return "estado não reconhecido (0x"+hex(b)+")";
            }
        }
        public List<Reading> snapshot() throws Exception {
            discover(); List<Reading> out=new ArrayList<>();
            Reply fuel=supportedQuery(3,2);
            out.add(new Reading("Estado da malha (sistema 1)","","03",fuel.state,null,fuel.state==State.OK?loop(fuel.data[0]):null));
            out.add(number(4,1,"Carga calculada","%",d->d[0]*100.0/255,false));
            out.add(number(5,1,"Líquido de arrefecimento","°C",d->d[0]-40,false));
            out.add(number(6,1,"STFT banco 1","%",d->d[0]*100.0/128-100,false));
            out.add(number(7,1,"LTFT banco 1","%",d->d[0]*100.0/128-100,false));
            out.add(number(0x0B,1,"MAP absoluta","kPa",this::map,true));
            out.add(number(0x0C,2,"Rotação","rpm",d->u16(d)/4.0,false));
            out.add(number(0x0D,1,"Velocidade","km/h",d->d[0],false));
            out.add(number(0x0E,1,"Avanço de ignição","°",d->d[0]/2.0-64,false));
            out.add(number(0x0F,1,"Temperatura do ar admitido","°C",d->d[0]-40,false));
            out.add(number(0x23,2,"Pressão relativa do rail","kPa",d->u16(d)*10.0,false));
            out.add(number(0x33,1,"Pressão atmosférica absoluta","kPa",d->d[0],false));
            out.add(number(0x44,2,"Lambda solicitado","λ",this::ratio,true));
            // Alternative J1979 wide-range sensor 1 reports; never assume these are independent sensors.
            out.add(number(0x24,4,"Lambda sensor 1 (via tensão)","λ",this::ratio,true));
            out.add(number(0x34,4,"Lambda sensor 1 (via corrente)","λ",this::ratio,true));
            out.add(number(0x52,1,"Teor de álcool informado pela ECU","%",d->d[0]*100.0/255,false));
            return out;
        }
    }
}
