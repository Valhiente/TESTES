package br.com.atlaz.auto

import org.junit.Assert.*
import org.junit.Test

class ObdParserTest {
    @Test fun parsesRpm() { assertEquals(1726.0, ObdParser.rpm("41 0C 1A F8\r>")!!, 0.01) }
    @Test fun parsesSpeed() { assertEquals(40, ObdParser.speedKmh("410D28>")) }
    @Test fun parsesCoolant() { assertEquals(90, ObdParser.coolantC("410582>")) }
    @Test fun parsesMap() { assertEquals(100, ObdParser.mapKpa("410B64>")) }
    @Test fun missingPidReturnsNull() { assertNull(ObdParser.rpm("NO DATA>")) }
}
