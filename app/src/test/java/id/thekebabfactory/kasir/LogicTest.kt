package id.thekebabfactory.kasir

import id.thekebabfactory.kasir.data.CartItem
import id.thekebabfactory.kasir.data.KasirRole
import id.thekebabfactory.kasir.data.Session
import id.thekebabfactory.kasir.data.canSeeReports
import id.thekebabfactory.kasir.data.isAdministrator
import id.thekebabfactory.kasir.data.kasirRole
import id.thekebabfactory.kasir.data.roleLabel
import id.thekebabfactory.kasir.data.Transaction
import id.thekebabfactory.kasir.data.capitalizeCategory
import id.thekebabfactory.kasir.data.TimeFilter
import id.thekebabfactory.kasir.print.EscPos
import id.thekebabfactory.kasir.util.aggregateMenuSales
import id.thekebabfactory.kasir.util.filterTransactions
import id.thekebabfactory.kasir.util.reportPeriodLabel
import id.thekebabfactory.kasir.util.fmtR
import id.thekebabfactory.kasir.util.formatDate
import id.thekebabfactory.kasir.util.formatThousands
import id.thekebabfactory.kasir.util.generateOrderId
import id.thekebabfactory.kasir.util.mergeTransactions
import id.thekebabfactory.kasir.util.parseIdDate
import id.thekebabfactory.kasir.util.parseIsoTimestamp
import id.thekebabfactory.kasir.util.parseRupiah
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class LogicTest {

    @Test
    fun formatRupiah_matchesPwa() {
        assertEquals("Rp 0", fmtR(0))
        assertEquals("Rp 15.000", fmtR(15000))
        assertEquals("Rp 1.250.000", fmtR(1250000))
        assertEquals("Rp 0", fmtR(-500))
        assertEquals("15.000", formatThousands(15000))
        assertEquals("999", formatThousands(999))
        assertEquals("1.000", formatThousands(1000))
    }

    @Test
    fun parseRupiah_stripsNonDigits() {
        assertEquals(15000L, parseRupiah("Rp 15.000"))
        assertEquals(25000L, parseRupiah("25.000"))
        assertEquals(0L, parseRupiah(""))
        assertEquals(0L, parseRupiah(null))
        assertEquals(0L, parseRupiah("Gratis"))
    }

    @Test
    fun escPosPadLR_32Columns() {
        val line = EscPos.padLR("TOTAL", "Rp15rb")
        assertEquals(32, line.length)
        assertTrue(line.startsWith("TOTAL"))
        assertTrue(line.endsWith("Rp15rb"))

        val exact = EscPos.padLR("a".repeat(20), "b".repeat(12))
        assertEquals(32, exact.length)

        val overflow = EscPos.padLR("x".repeat(30), "Rp100rb")
        assertEquals(32, overflow.length)
        assertTrue(overflow.endsWith(" Rp100rb"))
    }

    @Test
    fun escPosFeeLabel_likePwa() {
        assertEquals("Rp15rb", EscPos.feeLabel(15000))
        assertEquals("Rp1rb", EscPos.feeLabel(1500))
        assertEquals("Rp0rb", EscPos.feeLabel(400))
        assertEquals("Rp25rb", EscPos.feeLabel(25500))
    }

    @Test
    fun footerLines_splitsEscapedAndRealNewlines() {
        assertEquals(
            listOf("Terima kasih sudah memesan!", "#KebabFactoryPonorogo"),
            EscPos.footerLines("Terima kasih sudah memesan!\\n#KebabFactoryPonorogo")
        )
        assertEquals(listOf("A", "B"), EscPos.footerLines("A\nB"))
    }

    @Test
    fun generateOrderId_format() {
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(2026, Calendar.DECEMBER, 29, 10, 30, 0)
        val id = generateOrderId(cal.timeInMillis)
        assertTrue("Format salah: $id", Regex("^KF-261229-\\d{4}$").matches(id))
        val n = id.substringAfterLast("-").toInt()
        assertTrue(n in 1000..9999)
    }

    @Test
    fun formatDateAndTime_indonesian() {
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(2026, Calendar.DECEMBER, 29, 9, 5, 0)
        assertEquals("29/12/2026", formatDate(cal.timeInMillis))
        val parsed = parseIdDate("29/12/2026")
        val back = Calendar.getInstance().also { it.timeInMillis = parsed }
        assertEquals(2026, back.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, back.get(Calendar.MONTH))
        assertEquals(29, back.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun filterTransactions_todayYesterdayAll() {
        val cal = Calendar.getInstance()
        cal.set(2026, Calendar.DECEMBER, 29, 12, 0, 0)
        val now = cal.timeInMillis

        val today = Transaction(orderId = "KF-261229-1001", date = "29/12/2026", total = 20000)
        val yesterday = Transaction(orderId = "KF-261228-1002", date = "28/12/2026", total = 15000)
        val older = Transaction(orderId = "KF-261130-1003", date = "30/11/2026", total = 10000)
        val list = listOf(today, yesterday, older)

        assertEquals(listOf(today), filterTransactions(list, TimeFilter.TODAY, now = now))
        assertEquals(listOf(yesterday), filterTransactions(list, TimeFilter.YESTERDAY, now = now))
        assertEquals(list, filterTransactions(list, TimeFilter.ALL, now = now))
        assertEquals(
            listOf(today, yesterday),
            filterTransactions(list, TimeFilter.MONTHLY, now = now)
        )
    }

    @Test
    fun filterTransactions_customRangeInclusive() {
        val fromCal = Calendar.getInstance().also { it.clear(); it.set(2026, Calendar.DECEMBER, 28, 0, 0, 0) }
        val toCal = Calendar.getInstance().also { it.clear(); it.set(2026, Calendar.DECEMBER, 29, 23, 59, 59) }
        val a = Transaction(orderId = "A", date = "27/12/2026")
        val b = Transaction(orderId = "B", date = "28/12/2026")
        val c = Transaction(orderId = "C", date = "29/12/2026")
        val d = Transaction(orderId = "D", date = "30/12/2026")
        val result = filterTransactions(
            listOf(a, b, c, d),
            TimeFilter.CUSTOM,
            fromMillis = fromCal.timeInMillis,
            toMillis = toCal.timeInMillis,
            now = toCal.timeInMillis
        )
        assertEquals(listOf(b, c), result)
    }

    @Test
    fun parseIsoTimestamp_handlesServerFormats() {
        assertNotNull(parseIsoTimestamp("2026-12-29T07:00:00.000Z"))
        assertNotNull(parseIsoTimestamp("2026-12-29T07:00:00Z"))
        assertNotNull(parseIsoTimestamp("2026-12-29 07:00:00"))
    }

    @Test
    fun mergeTransactions_dedupesServerAndKeepsUnsyncedLocal() {
        val localSynced = Transaction(
            orderId = "KF-261228-1111", date = "28/12/2026", time = "20.00",
            items = listOf(CartItem(name = "Kebab Original", price = 10000, qty = 1)),
            total = 10000, synced = true, serverOrderId = "KF-261228-1111"
        )
        val localPending = Transaction(
            orderId = "KF-261229-2222", date = "29/12/2026", time = "15.00",
            total = 15000, synced = false
        )
        val serverSame = Transaction(
            orderId = "KF-261228-1111", date = "28/12/2026", time = "20.01",
            total = 10000, synced = true, serverOrderId = "KF-261228-1111",
            sumber = "KASIR", status = "Selesai"
        )
        val serverYesterday = Transaction(
            orderId = "KF-261228-3333", date = "28/12/2026", time = "19.00",
            total = 25000, synced = true, serverOrderId = "KF-261228-3333",
            sumber = "WHATSAPP", status = "Selesai"
        )
        val merged = mergeTransactions(
            listOf(localSynced, localPending),
            listOf(serverSame, serverYesterday)
        )
        assertEquals(3, merged.size)
        assertEquals(1, merged.count { it.orderId == "KF-261228-1111" })
        assertEquals("Kebab Original", merged.first { it.orderId == "KF-261228-1111" }.items[0].name)
        assertTrue(merged.any { it.orderId == "KF-261229-2222" && !it.synced })
        assertTrue(merged.any { it.orderId == "KF-261228-3333" })
    }

    @Test
    fun capitalizeCategory_removesBidSuffix() {
        assertEquals("Double", capitalizeCategory("Double Bid"))
        assertEquals("Triple", capitalizeCategory("triple bid"))
        assertEquals("Kebab", capitalizeCategory("kebab"))
    }

    @Test
    fun escPosWrapText_fullPaperWidth() {
        val lines = EscPos.wrapText("Jl. Raya Bajang (Timur Qoni'), Bajang, Mlarak, Ponorogo 63472", 32)
        assertTrue(lines.all { it.length <= 32 })
        assertTrue(lines.size >= 2)
        assertEquals(32, EscPos.padLR("TOTAL", "Rp 10.000").length)
    }

    @Test
    fun aggregateMenuSales_groupsQtyAndRevenueSortedByQty() {
        val txs = listOf(
            Transaction(
                orderId = "A", date = "01/01/2027", total = 35000,
                items = listOf(
                    CartItem(name = "Kebab Original", price = 10000, qty = 2),
                    CartItem(name = "Kebab Telur", price = 15000, qty = 1)
                )
            ),
            Transaction(
                orderId = "B", date = "01/01/2027", total = 30000,
                items = listOf(
                    CartItem(name = "Kebab Original", price = 10000, qty = 1),
                    CartItem(name = "Kebab Double", price = 20000, qty = 1)
                )
            )
        )
        val lines = aggregateMenuSales(txs)
        assertEquals(3, lines.size)
        assertEquals("Kebab Original", lines[0].name)
        assertEquals(3, lines[0].qty)
        assertEquals(30000L, lines[0].revenue)
        // qty sama (1): jumlah rupiah terbesar duluan
        assertEquals("Kebab Double", lines[1].name)
        assertEquals("Kebab Telur", lines[2].name)
        assertEquals(5, lines.sumOf { it.qty })
    }

    @Test
    fun reportPeriodLabel_namesPeriod() {
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(2027, Calendar.JANUARY, 1, 12, 0, 0)
        val now = cal.timeInMillis
        assertEquals("Hari Ini · 01/01/2027", reportPeriodLabel(TimeFilter.TODAY, now = now))
        assertEquals("Semua Periode", reportPeriodLabel(TimeFilter.ALL, now = now))
        assertTrue(reportPeriodLabel(TimeFilter.MONTHLY, now = now).contains("2027"))
    }

    @Test
    fun role_adminIsAdministratorAndSeesReports() {
        val admin = Session(sessionToken = "x", role = "admin")
        assertEquals(KasirRole.ADMINISTRATOR, admin.kasirRole)
        assertEquals("Administrator", admin.roleLabel)
        assertTrue(admin.isAdministrator)
        assertTrue(admin.canSeeReports)
    }

    @Test
    fun role_kasirDoesNotSeeReports() {
        val kasir = Session(sessionToken = "x", role = "kasir")
        assertEquals(KasirRole.KASIR, kasir.kasirRole)
        assertEquals("Kasir", kasir.roleLabel)
        assertFalse(kasir.isAdministrator)
        assertFalse(kasir.canSeeReports)
    }
}
