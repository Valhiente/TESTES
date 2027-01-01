package br.com.atlaz.auto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Read-only emissions diagnostics; single application payload, ISO 15765-4, ELM CAF1/ATH0. */
public final class FaultObd {
    private FaultObd() {}

    public enum State { OK, NO_DATA, INVALID, AMBIGUOUS, INCOMPLETE, ERROR, NOT_SUPPORTED, NO_FRAME }

    static final class Reply {
        final State state;
        final int[] bytes;
        Reply(State state, int... bytes) { this.state = state; this.bytes = bytes; }
    }

    private static String hex(int n) { return String.format(Locale.ROOT, "%02X", n); }
    private static String label(State s) {
        switch (s) {
            case OK: return "válido";
            case NO_DATA: return "sem resposta de dados";
            case AMBIGUOUS: return "múltiplas respostas / origem ambígua";
            case INCOMPLETE: return "resposta incompleta";
            case ERROR: return "erro da ECU/adaptador";
            case NOT_SUPPORTED: return "não anunciado para este quadro";
            case NO_FRAME: return "ECU informou ausência de quadro";
            default: return "formato não validado";
        }
    }

    // Exactly one non-echo line; reject ELM multi-frame labels, extra data and mixed outcomes.
    static Reply single(String raw, String command) {
        if (raw == null || !raw.endsWith(">")) return new Reply(State.INCOMPLETE);
        String body = raw.substring(0, raw.length()-1).toUpperCase(Locale.ROOT);
        if (body.indexOf('>') >= 0) return new Reply(State.INVALID);
        List<String> lines = new ArrayList<>();
        for (String line : body.split("[\\r\\n]+")) {
            String c = line.trim().replaceAll("[ \\t]", "");
            if (c.startsWith("SEARCHING...")) c = c.substring(12);
            if (!c.isEmpty() && !c.equals(command)) lines.add(c);
        }
        if (lines.size() > 1) return new Reply(State.AMBIGUOUS);
        if (lines.isEmpty()) return new Reply(State.INVALID);
        String c = lines.get(0);
        if (c.equals("NODATA")) return new Reply(State.NO_DATA);
        if (c.equals("?") || c.equals("STOPPED") || c.equals("UNABLETOCONNECT") ||
                c.contains("ERROR") || c.equals("BUFFERFULL") || c.startsWith("7F"))
            return new Reply(State.ERROR);
        if (!c.matches("(?:[0-9A-F]{2})+")) return new Reply(State.INVALID);
        int[] b = new int[c.length()/2];
        for (int i = 0; i < b.length; i++) b[i] = Integer.parseInt(c.substring(2*i, 2*i+2), 16);
        return new Reply(State.OK, b);
    }

    static boolean confirmedCan(String raw) {
        if (raw == null || !raw.endsWith(">")) return false;
        String body = raw.substring(0, raw.length()-1).toUpperCase(Locale.ROOT);
        if (body.indexOf('>') >= 0) return false;
        List<String> lines = new ArrayList<>();
        for (String line : body.split("[\\r\\n]+")) {
            String c = line.trim().replaceAll("[ \\t]", "");
            if (!c.isEmpty() && !c.equals("ATDPN")) lines.add(c);
        }
        return lines.size() == 1 && lines.get(0).matches("A?[6789]");
    }

    static String dtc(int a, int b) {
        return String.format(Locale.ROOT, "%c%d%01X%02X", "PCBU".charAt(a >>> 6),
                (a >>> 4) & 3, a & 15, b);
    }

    public static final class Codes {
        public final State state;
        public final List<String> codes;
        Codes(State state, List<String> codes) { this.state = state; this.codes = Collections.unmodifiableList(new ArrayList<>(codes)); }
        public String display() {
            if (state != State.OK) return label(state);
            return codes.isEmpty() ? "nenhum código na resposta recebida" : String.join(", ", codes);
        }
    }

    static Codes parseCodes(String raw, int mode) {
        if (mode != 3 && mode != 7 && mode != 10) throw new IllegalArgumentException("Modo não permitido");
        Reply r = single(raw, hex(mode));
        if (r.state != State.OK) return new Codes(r.state, Collections.emptyList());
        int[] b = r.bytes;
        // CAN only: extra count byte. No padding is accepted in a formatted application payload.
        if (b.length < 2 || b[0] != mode + 0x40 || b.length != 2 + 2*b[1])
            return new Codes(State.INVALID, Collections.emptyList());
        List<String> codes = new ArrayList<>();
        for (int i = 2; i < b.length; i += 2) {
            if (b[i] == 0 && b[i+1] == 0) return new Codes(State.INVALID, Collections.emptyList());
            String code = dtc(b[i], b[i+1]);
            if (codes.contains(code)) return new Codes(State.INVALID, Collections.emptyList());
            codes.add(code);
        }
        return new Codes(State.OK, codes);
    }

    static Reply parseFrame(String raw, int pid, int len) {
        Reply r = single(raw, "02" + hex(pid) + "00");
        if (r.state != State.OK) return r;
        int[] b = r.bytes;
        if (b.length != 3+len || b[0] != 0x42 || b[1] != pid || b[2] != 0)
            return new Reply(State.INVALID);
        return new Reply(State.OK, java.util.Arrays.copyOfRange(b, 3, b.length));
    }

    private static Reply frame(LiveObd.Transport transport, int pid, int len) throws Exception {
        return parseFrame(transport.request("02" + hex(pid) + "00"), pid, len);
    }

    private static boolean advertised(Reply mask, int pid) {
        return (mask.bytes[(pid-1)/8] & (0x80 >>> ((pid-1)%8))) != 0;
    }

    private static String frameValue(LiveObd.Transport t, Reply mask, int pid, int len,
                                     String name, String unit, double factor, double offset) throws Exception {
        String prefix = name + " [02 " + hex(pid) + " 00]: ";
        if (mask.state != State.OK) return prefix + "suporte do quadro não confirmado";
        if (!advertised(mask, pid)) return prefix + label(State.NOT_SUPPORTED);
        Reply r = frame(t, pid, len);
        if (r.state != State.OK) return prefix + label(r.state);
        int n = len == 2 ? 256*r.bytes[0]+r.bytes[1] : r.bytes[0];
        return prefix + String.format(Locale.ROOT, "%.2f %s", n*factor+offset, unit);
    }

    /** Exceptions end the session; all already accepted results are retained, no retry. */
    public static List<String> capture(LiveObd.Transport transport) {
        List<String> out = new ArrayList<>();
        try {
            if (!confirmedCan(transport.request("ATDPN"))) {
                out.add("DTC/quadro: protocolo CAN ISO 15765-4 não confirmado; consulta omitida.");
                return out;
            }
            String format = transport.request("ATCAF1");
            if (format == null || !format.toUpperCase(Locale.ROOT).matches(
                    "(?:ATCAF1[\\r\\n]+)?[ \\r\\n]*OK[ \\r\\n]*>")) {
                out.add("DTC/quadro: formatação CAN do adaptador não confirmada; consulta omitida.");
                return out;
            }
            out.add("Diagnóstico de emissões — CAN, cabeçalhos desligados; módulo não identificado.");
            out.add("Confirmados/armazenados [03]: " + parseCodes(transport.request("03"),3).display());
            out.add("Pendentes [07]: " + parseCodes(transport.request("07"),7).display());
            out.add("Permanentes [0A]: " + parseCodes(transport.request("0A"),10).display());
            Reply cause = frame(transport, 2, 2);
            if (cause.state != State.OK) {
                out.add("Freeze-frame 00 / DTC [02 02 00]: " + label(cause.state));
                return out;
            }
            if (cause.bytes[0] == 0 && cause.bytes[1] == 0) {
                out.add("Freeze-frame 00: " + label(State.NO_FRAME));
                return out;
            }
            out.add("Freeze-frame 00 / DTC informado [02 02 00]: " + dtc(cause.bytes[0],cause.bytes[1]));
            out.add("Valores do quadro consultados separadamente; vínculo à mesma ECU/DTC não comprovado.");
            Reply mask = frame(transport,0,4);
            if (mask.state != State.OK) {
                out.add("Suporte de PIDs do quadro [02 00 00]: " + label(mask.state));
                return out;
            }
            if (!advertised(mask,2)) {
                out.add("Máscara contradiz PID 02 recebido; valores adicionais omitidos.");
                return out;
            }
            out.add(frameValue(transport,mask,4,1,"Carga","%",100.0/255,0));
            out.add(frameValue(transport,mask,5,1,"Arrefecimento","°C",1,-40));
            out.add(frameValue(transport,mask,6,1,"STFT B1","%",100.0/128,-100));
            out.add(frameValue(transport,mask,7,1,"LTFT B1","%",100.0/128,-100));
            out.add(frameValue(transport,mask,12,2,"RPM","rpm",0.25,0));
            out.add(frameValue(transport,mask,13,1,"Velocidade","km/h",1,0));
        } catch (Exception e) {
            out.add("Captura de falhas interrompida; resultados parciais, sem conclusão sobre os campos restantes.");
        }
        return Collections.unmodifiableList(new ArrayList<>(out));
    }
}
