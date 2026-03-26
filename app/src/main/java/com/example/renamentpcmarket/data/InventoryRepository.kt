package com.example.renamentpcmarket.data

import com.example.renamentpcmarket.data.entity.InventorySessionEntity
import com.example.renamentpcmarket.data.entity.MovementRowEntity
import com.example.renamentpcmarket.data.entity.ScanEntity
import com.example.renamentpcmarket.data.entity.SnapshotRowEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class InventoryRepository(private val db: AppDatabase) {

    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    init {
        ensureActiveSession()
    }

    fun createSession(
        name: String,
        targetDate: String,
        countDate: String
    ): Long {
        val rawTargetDate = targetDate.trim()
        val rawCountDate = countDate.trim()
        val isTargetDateConfigured = rawTargetDate.isNotBlank()
        val normalizedTargetDate = rawTargetDate.ifBlank { DEFAULT_INVENTORY_DATE }
        val normalizedCountDate = rawCountDate.ifBlank { normalizedTargetDate }
        val isCountDateConfigured = rawCountDate.isNotBlank() || isTargetDateConfigured
        validateDate(normalizedTargetDate)
        validateDate(normalizedCountDate)

        val sourceReferenceRows = findReferenceRows(normalizedTargetDate)
        val sessionId = db.sessionDao().insert(
            InventorySessionEntity(
                name = name.trim().ifBlank {
                    if (isCountDateConfigured) "Dzień liczenia $normalizedCountDate" else DEFAULT_SESSION_NAME
                },
                targetDate = normalizedTargetDate,
                countDate = normalizedCountDate,
                mode = SessionMode.BACKWARD.name,
                countSourcePreference = CountSourcePreference.APP_ONLY.name,
                inventoryMarkerMode = InventoryMarkerMode.IGNORE.name,
                createdAt = System.currentTimeMillis(),
                isActive = true,
                isScanDataFrozen = false,
                isTargetDateConfigured = isTargetDateConfigured,
                isCountDateConfigured = isCountDateConfigured
            )
        )
        db.sessionDao().setActive(sessionId)

        if (sourceReferenceRows.isNotEmpty()) {
            val copiedRows = sourceReferenceRows.map {
                it.copy(
                    id = 0,
                    sessionId = sessionId,
                    sourceFile = it.sourceFile ?: "kopiuj_stan_bazowy"
                )
            }
            replaceSnapshots(sessionId, SnapshotSourceType.REFERENCE, copiedRows)
        }
        return sessionId
    }

    fun getActiveSession(): InventorySessionEntity = ensureActiveSession()

    fun setActiveSession(sessionId: Long) {
        if (db.sessionDao().getById(sessionId) != null) {
            db.sessionDao().setActive(sessionId)
        }
    }

    fun getSessionOptions(): List<SessionOption> {
        val activeSession = ensureActiveSession()
        return sessionsForInventory(activeSession.targetDate).map { session ->
            val activeLabel = if (session.isActive) " • aktywny" else ""
            val frozenLabel = if (session.isScanDataFrozen) " • zamrożone" else ""
            SessionOption(
                id = session.id,
                label = "${displayCountDate(session, hiddenLabel = HIDDEN_COUNT_DATE_OPTION_LABEL)} • ${session.name}$frozenLabel$activeLabel"
            )
        }
    }

    fun getDashboardSummary(): DashboardSummary {
        val session = ensureActiveSession()
        val items = loadInventoryItems(session)
        val counts = scansForVisibleSessions(session)
        return DashboardSummary(
            activeSessionLabel = sessionLabel(session),
            importedProducts = items.count { it.referenceQuantity != null || it.expectedTodayQuantity != null },
            departments = items.map { it.displayDepartment }.distinct().size,
            countEntries = counts.size,
            countedUnits = counts.sumOf { it.quantity },
            differingProducts = items.count { it.matchesStatus(InventoryStatusFilter.DIFFERENCES) },
            movementRows = db.movementDao().getBySession(session.id).size,
            readinessText = buildReadinessText(getImportSummary()),
            isScanDataFrozen = session.isScanDataFrozen
        )
    }

    fun getImportSummary(): ImportSummary {
        val session = ensureActiveSession()
        val referenceRows = findReferenceRows(session.targetDate)
        val dayStartRows = db.snapshotDao().getBySessionAndType(session.id, SnapshotSourceType.DAY_START.name)
        val dayEndRows = db.snapshotDao().getBySessionAndType(session.id, SnapshotSourceType.DAY_END.name)
        val movementRows = db.movementDao().getBySession(session.id)
        val todayCounts = db.scanDao().getAllForSession(session.id)
        val earlierCounts = scansForPreviousSessions(session)

        val notes = buildList {
            if (session.isScanDataFrozen) add("Dane liczenia dla aktywnego dnia są zamrożone.")
            if (referenceRows.isEmpty()) add("Brak stanu bazowego na dzień inwentaryzacji.")
            if (dayStartRows.isEmpty()) add("Brak stanu na początek dnia liczenia.")
            if (dayEndRows.isEmpty()) add("Brak stanu na koniec dnia liczenia.")
            if (movementRows.isEmpty() && session.countDate != session.targetDate) {
                add("Brak ruchów od dnia inwentaryzacji do końca wybranego dnia liczenia.")
            }
            if (todayCounts.isEmpty()) add("Brak wpisów liczenia dla aktywnego dnia.")
        }

        return ImportSummary(
            session = session.toHeader(),
            referenceRows = referenceRows.size,
            referenceDistinctEans = referenceRows.map { it.ean }.distinct().size,
            referenceFile = referenceRows.firstNotNullOfOrNull { it.sourceFile },
            dayStartRows = dayStartRows.size,
            dayStartDistinctEans = dayStartRows.map { it.ean }.distinct().size,
            dayStartFile = dayStartRows.firstNotNullOfOrNull { it.sourceFile },
            dayEndRows = dayEndRows.size,
            dayEndDistinctEans = dayEndRows.map { it.ean }.distinct().size,
            dayEndFile = dayEndRows.firstNotNullOfOrNull { it.sourceFile },
            movementRows = movementRows.size,
            movementDistinctEans = movementRows.map { it.ean }.distinct().size,
            movementFile = movementRows.firstNotNullOfOrNull { it.sourceFile },
            movementDateRange = movementRows.dateRangeText(),
            countTodayRows = todayCounts.size,
            countTodayDistinctEans = todayCounts.map { it.ean }.distinct().size,
            countEarlierRows = earlierCounts.size,
            countEarlierDistinctEans = earlierCounts.map { it.ean }.distinct().size,
            readyForCalculation = referenceRows.isNotEmpty(),
            notes = notes
        )
    }

    fun getDepartmentOptions(): List<String> =
        loadInventoryItems(ensureActiveSession())
            .map { it.displayDepartment }
            .distinct()
            .sortedBy { it.lowercase() }

    fun getCatalogItems(
        query: String = "",
        department: String? = null,
        status: InventoryStatusFilter = InventoryStatusFilter.ALL
    ): List<InventoryItem> =
        loadInventoryItems(ensureActiveSession()).filter { item ->
            item.matchesQuery(query) &&
                (department.isNullOrBlank() || item.displayDepartment == department) &&
                item.matchesStatus(status)
        }

    fun getReports(department: String? = null): ReportsData {
        val session = ensureActiveSession()
        val items = loadInventoryItems(session)
            .filter { department.isNullOrBlank() || it.displayDepartment == department }
        val summaries = items
            .groupBy { it.displayDepartment }
            .map { (departmentName, rows) ->
                DepartmentSummary(
                    department = departmentName,
                    productCount = rows.size,
                    referenceTotal = rows.sumOf { it.referenceQuantity ?: 0 },
                    countedTotal = rows.sumOf { it.totalCountedQuantity ?: 0 },
                    differenceTotal = rows.sumOf { it.difference ?: 0 },
                    highConfidenceCount = rows.count { it.confidence == ConfidenceLevel.HIGH },
                    lowConfidenceCount = rows.count { it.confidence == ConfidenceLevel.LOW }
                )
            }
            .sortedBy { it.department.lowercase() }

        val overview = DashboardSummary(
            activeSessionLabel = sessionLabel(session),
            importedProducts = items.count { it.referenceQuantity != null || it.expectedTodayQuantity != null },
            departments = summaries.size,
            countEntries = scansForVisibleSessions(session).size,
            countedUnits = scansForVisibleSessions(session).sumOf { it.quantity },
            differingProducts = items.count { it.matchesStatus(InventoryStatusFilter.DIFFERENCES) },
            movementRows = db.movementDao().getBySession(session.id).size,
            readinessText = buildReadinessText(getImportSummary()),
            isScanDataFrozen = session.isScanDataFrozen
        )

        return ReportsData(
            overview = overview,
            summaries = summaries,
            differenceItems = items.filter { it.matchesStatus(InventoryStatusFilter.DIFFERENCES) },
            lowConfidenceItems = items.filter { it.confidence == ConfidenceLevel.LOW }
        )
    }

    fun getRecentHistory(limit: Int): List<CountHistoryItem> {
        val session = ensureActiveSession()
        val scans = scansForVisibleSessions(session)
            .sortedByDescending { it.scannedAt }
            .take(limit)
        return buildHistoryItems(session, scans)
    }

    fun getHistory(
        query: String = "",
        department: String? = null
    ): List<CountHistoryItem> {
        val session = ensureActiveSession()
        return buildHistoryItems(session, scansForVisibleSessions(session))
            .filter { item ->
                item.matchesQuery(query) && (department.isNullOrBlank() || item.department == department)
            }
    }

    fun getItemDetails(ean: String): InventoryItemDetails? {
        val session = ensureActiveSession()
        val item = loadInventoryItems(session).firstOrNull { it.ean == ean } ?: return null
        val visibleSessionIds = visibleSessions(session).map { it.id }.toSet()
        val movements = db.movementDao().getBySession(session.id)
            .filter { it.ean == ean }
            .sortedBy { it.movementDate }
        val allCounts = scansForVisibleSessions(session).filter { it.ean == ean && it.sessionId in visibleSessionIds }
        val todayEntries = allCounts.filter { it.sessionId == session.id }
        val earlierEntries = allCounts.filter { it.sessionId != session.id }

        val movementLines = movements.map { row ->
            buildString {
                append(row.movementDate)
                append(" • dostawy: ${row.deliveryQty}")
                append(" • sprzedaż: ${row.saleQty}")
                row.balanceQty?.let { append(" • stan: $it") }
                row.inventoryMarker?.takeUnless(String::isBlank)?.let { append(" • marker: $it") }
            }
        }

        return InventoryItemDetails(
            item = item,
            inventoryLabel = sessionLabel(session),
            todayCountEntries = todayEntries.size,
            earlierCountEntries = earlierEntries.size,
            movementLines = movementLines,
            calculationFormula = buildFormulaDescription(item),
            notes = item.note.split(" • ").filter { it.isNotBlank() }
        )
    }

    fun getScanLookup(ean: String): ScanLookup {
        val session = ensureActiveSession()
        val item = loadInventoryItems(session).firstOrNull { it.ean == ean }
        return ScanLookup(
            ean = ean,
            name = item?.displayName ?: "Brak w kartotece inwentaryzacji",
            department = item?.displayDepartment ?: "Bez działu",
            referenceQuantity = item?.referenceQuantity,
            expectedTodayQuantity = item?.expectedTodayQuantity,
            totalCountedQuantity = item?.totalCountedQuantity,
            todayCountedQuantity = item?.todayCountedQuantity,
            previousCountedQuantity = item?.previousCountedQuantity,
            dayStartQuantity = item?.dayStartQuantity,
            dayEndQuantity = item?.dayEndQuantity,
            countedTodayEntries = item?.countedTodayEntries ?: 0,
            countedEarlierEntries = item?.countedEarlierEntries ?: 0
        )
    }

    fun insertScan(ean: String, quantity: Int) {
        val session = ensureActiveSession()
        requireEditableSession(session)
        val snapshot = findBestSnapshotForEan(session.targetDate, session.id, ean)
        db.scanDao().insert(
            ScanEntity(
                sessionId = session.id,
                ean = ean,
                quantity = quantity,
                scannedAt = System.currentTimeMillis(),
                sourceType = CountEntrySourceType.APP.name,
                sourceFile = null,
                name = snapshot?.name,
                department = snapshot?.department
            )
        )
    }

    fun updateScan(scanId: Long, quantity: Int) {
        val scan = db.scanDao().getById(scanId) ?: return
        val session = db.sessionDao().getById(scan.sessionId) ?: return
        requireEditableSession(session)
        db.scanDao().updateQuantity(scanId, quantity)
    }

    fun deleteScan(scanId: Long) {
        val scan = db.scanDao().getById(scanId) ?: return
        val session = db.sessionDao().getById(scan.sessionId) ?: return
        requireEditableSession(session)
        db.scanDao().deleteById(scanId)
    }

    fun replaceSnapshots(sessionId: Long, sourceType: SnapshotSourceType, rows: List<SnapshotRowEntity>) {
        db.runInTransaction {
            db.snapshotDao().deleteBySessionAndType(sessionId, sourceType.name)
            if (rows.isNotEmpty()) db.snapshotDao().insertAll(rows)
        }
    }

    fun replaceMovements(sessionId: Long, rows: List<MovementRowEntity>) {
        db.runInTransaction {
            db.movementDao().deleteBySession(sessionId)
            if (rows.isNotEmpty()) db.movementDao().insertAll(rows)
        }
    }

    fun replaceImportedCounts(sessionId: Long, rows: List<ScanEntity>) {
        db.sessionDao().getById(sessionId)?.let(::requireEditableSession)
        db.runInTransaction {
            db.scanDao().deleteBySessionAndSourceType(sessionId, CountEntrySourceType.FILE.name)
            if (rows.isNotEmpty()) db.scanDao().insertAll(rows)
        }
    }

    fun setScanDataFrozen(sessionId: Long, frozen: Boolean) {
        if (db.sessionDao().getById(sessionId) != null) {
            db.sessionDao().updateScanFreeze(sessionId, frozen)
        }
    }

    fun clearDatabase() {
        db.clearAllTables()
        ensureActiveSession()
    }

    fun getSessionHeader(): SessionHeader = ensureActiveSession().toHeader()

    private fun ensureActiveSession(): InventorySessionEntity {
        db.sessionDao().getActive()?.let { return it }
        db.sessionDao().getAll().firstOrNull()?.let {
            db.sessionDao().setActive(it.id)
            return db.sessionDao().getById(it.id) ?: it
        }

        val sessionId = db.sessionDao().insert(
            InventorySessionEntity(
                name = DEFAULT_SESSION_NAME,
                targetDate = DEFAULT_INVENTORY_DATE,
                countDate = DEFAULT_INVENTORY_DATE,
                mode = SessionMode.BACKWARD.name,
                countSourcePreference = CountSourcePreference.APP_ONLY.name,
                inventoryMarkerMode = InventoryMarkerMode.IGNORE.name,
                createdAt = System.currentTimeMillis(),
                isActive = true,
                isScanDataFrozen = false,
                isTargetDateConfigured = false,
                isCountDateConfigured = false
            )
        )
        db.sessionDao().setActive(sessionId)
        return db.sessionDao().getById(sessionId)!!
    }

    private fun loadInventoryItems(session: InventorySessionEntity): List<InventoryItem> {
        val referenceByEan = findReferenceRows(session.targetDate).aggregateByEan()
        val dayStartByEan = db.snapshotDao().getBySessionAndType(session.id, SnapshotSourceType.DAY_START.name).aggregateByEan()
        val dayEndByEan = db.snapshotDao().getBySessionAndType(session.id, SnapshotSourceType.DAY_END.name).aggregateByEan()
        val movementsByEan = db.movementDao().getBySession(session.id).groupBy { it.ean }

        val todayCounts = db.scanDao().getAllForSession(session.id)
        val previousCounts = scansForPreviousSessions(session)
        val visibleCounts = previousCounts + todayCounts
        val todayCountsByEan = todayCounts.groupBy { it.ean }
        val previousCountsByEan = previousCounts.groupBy { it.ean }
        val visibleCountsByEan = visibleCounts.groupBy { it.ean }

        val allEans = linkedSetOf<String>().apply {
            addAll(referenceByEan.keys)
            addAll(dayStartByEan.keys)
            addAll(dayEndByEan.keys)
            addAll(movementsByEan.keys)
            addAll(visibleCountsByEan.keys)
        }

        return allEans.map { ean ->
            val reference = referenceByEan[ean]
            val dayStart = dayStartByEan[ean]
            val dayEnd = dayEndByEan[ean]
            val movementSummary = calculateMovementSummary(movementsByEan[ean].orEmpty())
            val todayEntries = todayCountsByEan[ean].orEmpty()
            val previousEntries = previousCountsByEan[ean].orEmpty()
            val visibleEntries = visibleCountsByEan[ean].orEmpty()
            val totalCount = visibleEntries.sumIfAny()
            val todayCount = todayEntries.sumIfAny()
            val previousCount = previousEntries.sumIfAny()
            val expectedToday = when {
                dayEnd != null -> dayEnd.quantity
                reference != null -> reference.quantity + movementSummary.deliveries - movementSummary.sales
                else -> dayStart?.quantity
            }

            val notes = buildList {
                if (todayEntries.isNotEmpty()) add("Liczone dziś: ${todayEntries.sumOf { it.quantity }}")
                if (previousEntries.isNotEmpty()) add("Liczone wcześniej: ${previousEntries.sumOf { it.quantity }}")
                dayStart?.quantity?.let { add("Stan na początek dnia: $it") }
                dayEnd?.quantity?.let { add("Stan na koniec dnia: $it") }
                if (movementSummary.relevantMovementCount > 0) {
                    add("Ruchy do dnia: dostawy ${movementSummary.deliveries}, sprzedaż ${movementSummary.sales}")
                }
                if (reference == null) add("Brak stanu bazowego dla produktu.")
            }

            val name = reference?.name ?: dayEnd?.name ?: dayStart?.name ?: visibleEntries.firstNotNullOfOrNull { it.name } ?: movementsByEan[ean]
                ?.firstNotNullOfOrNull { it.name }
            val department = reference?.department ?: dayEnd?.department ?: dayStart?.department ?: visibleEntries.firstNotNullOfOrNull { it.department } ?: movementsByEan[ean]
                ?.firstNotNullOfOrNull { it.department }

            InventoryItem(
                ean = ean,
                name = name,
                department = department,
                referenceQuantity = reference?.quantity,
                expectedTodayQuantity = expectedToday,
                totalCountedQuantity = totalCount,
                todayCountedQuantity = todayCount,
                previousCountedQuantity = previousCount,
                dayStartQuantity = dayStart?.quantity,
                dayEndQuantity = dayEnd?.quantity,
                deliveries = movementSummary.deliveries,
                sales = movementSummary.sales,
                difference = if (reference?.quantity != null && totalCount != null) totalCount - reference.quantity else null,
                confidence = determineConfidence(
                    referenceQuantity = reference?.quantity,
                    expectedTodayQuantity = expectedToday,
                    totalCountedQuantity = totalCount,
                    todayEntryCount = todayEntries.size,
                    previousEntryCount = previousEntries.size,
                    movementCount = movementSummary.relevantMovementCount,
                    hasDayEndSnapshot = dayEnd != null
                ),
                countedTodayEntries = todayEntries.size,
                countedEarlierEntries = previousEntries.size,
                note = notes.joinToString(" • ")
            )
        }.sortedWith(
            compareBy<InventoryItem>(
                { it.displayDepartment.lowercase() },
                { it.displayName.lowercase() },
                { it.ean }
            )
        )
    }

    private fun buildHistoryItems(
        currentSession: InventorySessionEntity,
        scans: List<ScanEntity>
    ): List<CountHistoryItem> {
        val sessionsById = visibleSessions(currentSession).associateBy { it.id }
        val itemsByEan = loadInventoryItems(currentSession).associateBy { it.ean }
        val totalsByEan = scansForVisibleSessions(currentSession)
            .groupBy { it.ean }
            .mapValues { (_, entries) -> entries.sumOf { it.quantity } }

        return scans.map { scan ->
            val owner = sessionsById[scan.sessionId]
            val item = itemsByEan[scan.ean]
            CountHistoryItem(
                id = scan.id,
                sessionId = scan.sessionId,
                sessionName = owner?.name ?: "Dzień liczenia",
                countDate = owner?.let(::displayCountDate) ?: "-",
                ean = scan.ean,
                productName = scan.name?.takeUnless { it.isBlank() } ?: item?.displayName ?: "Produkt nierozpoznany",
                department = scan.department?.takeUnless { it.isBlank() } ?: item?.displayDepartment ?: "Bez działu",
                quantity = scan.quantity,
                totalForEan = totalsByEan[scan.ean] ?: 0,
                sourceType = CountEntrySourceType.valueOf(scan.sourceType),
                scannedAt = scan.scannedAt,
                isCurrentDay = scan.sessionId == currentSession.id,
                isFrozen = owner?.isScanDataFrozen ?: false
            )
        }.sortedByDescending { it.scannedAt }
    }

    private fun determineConfidence(
        referenceQuantity: Int?,
        expectedTodayQuantity: Int?,
        totalCountedQuantity: Int?,
        todayEntryCount: Int,
        previousEntryCount: Int,
        movementCount: Int,
        hasDayEndSnapshot: Boolean
    ): ConfidenceLevel =
        when {
            referenceQuantity == null -> ConfidenceLevel.LOW
            totalCountedQuantity == null -> ConfidenceLevel.LOW
            hasDayEndSnapshot -> ConfidenceLevel.HIGH
            expectedTodayQuantity != null && movementCount > 0 -> ConfidenceLevel.MEDIUM
            todayEntryCount > 0 || previousEntryCount > 0 -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }

    private fun calculateMovementSummary(rows: List<MovementRowEntity>): MovementSummary =
        MovementSummary(
            deliveries = rows.sumOf { it.deliveryQty },
            sales = rows.sumOf { it.saleQty },
            relevantMovementCount = rows.size
        )

    private fun sessionsForInventory(targetDate: String): List<InventorySessionEntity> =
        db.sessionDao().getAll()
            .filter { it.targetDate == targetDate }
            .sortedWith(compareBy<InventorySessionEntity>({ parseDateSafely(it.countDate) ?: LocalDate.MAX }, { it.createdAt }, { it.id }))

    private fun visibleSessions(currentSession: InventorySessionEntity): List<InventorySessionEntity> =
        sessionsForInventory(currentSession.targetDate)
            .filter { compareSessions(it, currentSession) <= 0 }

    private fun previousSessions(currentSession: InventorySessionEntity): List<InventorySessionEntity> =
        visibleSessions(currentSession)
            .filter { it.id != currentSession.id }

    private fun scansForVisibleSessions(currentSession: InventorySessionEntity): List<ScanEntity> =
        visibleSessions(currentSession).flatMap { db.scanDao().getAllForSession(it.id) }

    private fun scansForPreviousSessions(currentSession: InventorySessionEntity): List<ScanEntity> =
        previousSessions(currentSession).flatMap { db.scanDao().getAllForSession(it.id) }

    private fun compareSessions(
        left: InventorySessionEntity,
        right: InventorySessionEntity
    ): Int {
        val leftDate = parseDateSafely(left.countDate)
        val rightDate = parseDateSafely(right.countDate)
        val dateComparison = when {
            leftDate == null && rightDate == null -> 0
            leftDate == null -> 1
            rightDate == null -> -1
            else -> leftDate.compareTo(rightDate)
        }
        if (dateComparison != 0) return dateComparison
        val createdAtComparison = left.createdAt.compareTo(right.createdAt)
        if (createdAtComparison != 0) return createdAtComparison
        return left.id.compareTo(right.id)
    }

    private fun findReferenceRows(targetDate: String): List<SnapshotRowEntity> {
        val sessions = sessionsForInventory(targetDate).sortedByDescending { it.createdAt }
        sessions.forEach { session ->
            val rows = db.snapshotDao().getBySessionAndType(session.id, SnapshotSourceType.REFERENCE.name)
            if (rows.isNotEmpty()) return rows
        }
        return emptyList()
    }

    private fun findBestSnapshotForEan(
        targetDate: String,
        sessionId: Long,
        ean: String
    ): SnapshotAggregate? {
        val dayEnd = db.snapshotDao().getBySessionAndType(sessionId, SnapshotSourceType.DAY_END.name)
            .filter { it.ean == ean }
            .aggregateByEan()[ean]
        val dayStart = db.snapshotDao().getBySessionAndType(sessionId, SnapshotSourceType.DAY_START.name)
            .filter { it.ean == ean }
            .aggregateByEan()[ean]
        val reference = findReferenceRows(targetDate)
            .filter { it.ean == ean }
            .aggregateByEan()[ean]
        return dayEnd ?: dayStart ?: reference
    }

    private fun buildReadinessText(summary: ImportSummary): String =
        when {
            summary.referenceRows == 0 -> "Najpierw zaimportuj stan na dzień inwentaryzacji."
            summary.dayEndRows > 0 && summary.movementRows > 0 -> "Dzień liczenia jest dobrze przygotowany."
            summary.dayStartRows > 0 || summary.dayEndRows > 0 -> "Dzień liczenia ma część danych, ale warto uzupełnić brakujące importy."
            else -> "Możesz liczyć już teraz, ale bez dodatkowych stanów dziennych."
        }

    private fun buildFormulaDescription(item: InventoryItem): String {
        val expectedText = when {
            item.dayEndQuantity != null ->
                "Stan spodziewany dnia = stan na koniec dnia liczenia = ${item.dayEndQuantity}"

            item.referenceQuantity != null ->
                "Stan spodziewany dnia = ${item.referenceQuantity} + ${item.deliveries} - ${item.sales} = ${item.expectedTodayQuantity ?: "-"}"

            item.dayStartQuantity != null ->
                "Stan spodziewany dnia = stan na początek dnia liczenia = ${item.dayStartQuantity}"

            else -> "Brak danych do ustalenia stanu spodziewanego dnia."
        }
        val differenceText =
            "Niezgodność = ${item.totalCountedQuantity ?: "-"} - ${item.referenceQuantity ?: "-"} = ${item.difference ?: "-"}"
        return "$expectedText\n$differenceText"
    }

    private fun sessionLabel(session: InventorySessionEntity): String =
        "Inwentaryzacja ${displayTargetDate(session)} • dzień liczenia ${displayCountDate(session)}"

    private fun InventorySessionEntity.toHeader(): SessionHeader =
        SessionHeader(
            id = id,
            name = name,
            targetDate = targetDate,
            countDate = countDate,
            isScanDataFrozen = isScanDataFrozen,
            isTargetDateConfigured = isTargetDateConfigured,
            isCountDateConfigured = isCountDateConfigured
        )

    private fun requireEditableSession(session: InventorySessionEntity) {
        check(!session.isScanDataFrozen) {
            "Zeskanowane dane dla tego dnia są zamrożone."
        }
    }

    private fun displayTargetDate(
        session: InventorySessionEntity,
        hiddenLabel: String = HIDDEN_DATE_LABEL
    ): String = if (session.isTargetDateConfigured) session.targetDate else hiddenLabel

    private fun displayCountDate(
        session: InventorySessionEntity,
        hiddenLabel: String = HIDDEN_DATE_LABEL
    ): String = if (session.isCountDateConfigured) session.countDate else hiddenLabel

    private fun List<SnapshotRowEntity>.aggregateByEan(): Map<String, SnapshotAggregate> =
        groupBy { it.ean }.mapValues { (_, rows) ->
            SnapshotAggregate(
                quantity = rows.sumOf { it.quantity },
                name = rows.firstNotNullOfOrNull { it.name?.trim()?.takeUnless(String::isBlank) },
                department = rows.firstNotNullOfOrNull { it.department?.trim()?.takeUnless(String::isBlank) }
            )
        }

    private fun List<ScanEntity>.sumIfAny(): Int? =
        takeIf { it.isNotEmpty() }?.sumOf { it.quantity }

    private fun List<MovementRowEntity>.dateRangeText(): String {
        if (isEmpty()) return "-"
        val minDate = minOf { it.movementDate }
        val maxDate = maxOf { it.movementDate }
        return if (minDate == maxDate) minDate else "$minDate - $maxDate"
    }

    private fun InventoryItem.matchesQuery(query: String): Boolean {
        if (query.isBlank()) return true
        val normalized = query.trim().lowercase()
        return ean.lowercase().contains(normalized) ||
            displayName.lowercase().contains(normalized) ||
            displayDepartment.lowercase().contains(normalized)
    }

    private fun CountHistoryItem.matchesQuery(query: String): Boolean {
        if (query.isBlank()) return true
        val normalized = query.trim().lowercase()
        return ean.lowercase().contains(normalized) ||
            productName.lowercase().contains(normalized) ||
            department.lowercase().contains(normalized) ||
            countDate.lowercase().contains(normalized) ||
            sourceType.label.lowercase().contains(normalized)
    }

    private fun InventoryItem.matchesStatus(status: InventoryStatusFilter): Boolean =
        when (status) {
            InventoryStatusFilter.ALL -> true
            InventoryStatusFilter.DIFFERENCES -> difference != null && difference != 0
            InventoryStatusFilter.SURPLUS -> difference != null && difference > 0
            InventoryStatusFilter.SHORTAGE -> difference != null && difference < 0
            InventoryStatusFilter.COUNTED_TODAY -> countedTodayEntries > 0
            InventoryStatusFilter.COUNTED_EARLIER -> countedEarlierEntries > 0
            InventoryStatusFilter.NO_REFERENCE -> referenceQuantity == null
            InventoryStatusFilter.NOT_COUNTED -> totalCountedQuantity == null
        }

    private fun validateDate(value: String) {
        require(runCatching { LocalDate.parse(value.trim(), dateFormatter) }.isSuccess) {
            "Data musi mieć format yyyy-MM-dd"
        }
    }

    private fun parseDateSafely(value: String): LocalDate? =
        runCatching { LocalDate.parse(value, dateFormatter) }.getOrNull()

    private data class SnapshotAggregate(
        val quantity: Int,
        val name: String?,
        val department: String?
    )

    private data class MovementSummary(
        val deliveries: Int,
        val sales: Int,
        val relevantMovementCount: Int
    )

    companion object {
        private const val DEFAULT_INVENTORY_DATE = "2025-12-31"
        private const val DEFAULT_SESSION_NAME = "Nowa inwentaryzacja"
        private const val HIDDEN_DATE_LABEL = "ustaw ręcznie"
        private const val HIDDEN_COUNT_DATE_OPTION_LABEL = "data do ustawienia"
    }
}
