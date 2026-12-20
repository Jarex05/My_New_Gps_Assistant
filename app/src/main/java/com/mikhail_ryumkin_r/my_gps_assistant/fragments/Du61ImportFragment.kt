package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.WarningEditorRoute
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.DialogDu61PreviewTitleBinding
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentDu61ImportBinding
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemDu61PresetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.Du61LimitImport
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.Du61PantographImport
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Limit
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Match
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Pantograph
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Parser
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61PdfReader
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Preset
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61PresetStore
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Row
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61SectionOrder
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningProfile
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import kotlinx.coroutines.flow.first
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Du61ImportFragment : Fragment() {
    private var binding: FragmentDu61ImportBinding? = null
    private var rows = emptyList<Du61Row>()
    private var fileLabel: String? = null
    private var fileDirection: Du61Direction? = null
    private var directionBeforePdfReplacement: Du61Direction? = null
    private var pendingPdfRoute: WarningEditorRoute? = null
    private var loadedPdfRoute: WarningEditorRoute? = null
    private var dialog: AlertDialog? = null
    private var busy = false
    private lateinit var dbManager: MyDbManagerLimitations
    private lateinit var presetStore: Du61PresetStore
    private var presets = mutableListOf(Du61Preset())
    private val presetCards = mutableListOf<ItemDu61PresetBinding>()
    private val routeDao get() = (requireContext().applicationContext as MainApp).database.getDao()

    private data class ImportRouteCheck(
        val limits: List<Du61LimitImport>,
        val pantographs: List<Du61PantographImport>,
        val gaps: Set<WarningAddress> = emptySet(),
        val unresolvedLimits: List<Du61Limit> = emptyList(),
    )

    private val openPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val previousDirection = directionBeforePdfReplacement
        directionBeforePdfReplacement = null
        val route = pendingPdfRoute
        pendingPdfRoute = null
        val screen = binding ?: return@registerForActivityResult
        if (uri != null && route != null) {
            readPdf(uri, route)
        } else {
            if (previousDirection != null) checkDirection(screen, previousDirection)
            if (uri != null) showStatus(getString(R.string.du61_select_route))
            render()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString(STATE_PENDING_ROUTE_TITLE)?.let { title ->
            pendingPdfRoute = WarningEditorRoute(savedInstanceState.getInt(STATE_PENDING_ROUTE_ID), title)
        }
        directionBeforePdfReplacement = Du61Direction.entries.firstOrNull {
            it.name == savedInstanceState?.getString(STATE_PREVIOUS_DIRECTION)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingPdfRoute?.let {
            outState.putInt(STATE_PENDING_ROUTE_ID, it.id)
            outState.putString(STATE_PENDING_ROUTE_TITLE, it.title)
        }
        outState.putString(STATE_PREVIOUS_DIRECTION, directionBeforePdfReplacement?.name)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val view = FragmentDu61ImportBinding.inflate(inflater, container, false)
        binding = view
        return view.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val screen = checkNotNull(binding)
        dbManager = MyDbManagerLimitations(requireContext().applicationContext)
        presetStore = Du61PresetStore(requireContext().applicationContext)
        setupPresets(screen)
        screen.selectPdf.setOnClickListener {
            chooseRouteForPdf(screen)
        }
        // # Кодекс: проверяем соответствие уже загруженному PDF при ручном выборе направления.
        val onDirectionClick = View.OnClickListener {
            val detected = fileDirection
            if (detected != null && detected != selectedDirection(screen)) {
                showDirectionMismatch(screen, detected, manuallyChanged = true)
            }
        }
        screen.du61Even.setOnClickListener(onDirectionClick)
        screen.du61Odd.setOnClickListener(onDirectionClick)
        // # Кодекс: правила ввода доступны в отдельном окне, чтобы форма помещалась целиком.
        screen.filterHelp.setOnClickListener {
            dialog = AlertDialog.Builder(requireContext())
                .setTitle(R.string.du61_filter_help_title)
                .setMessage(R.string.du61_filter_help)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
        screen.deleteImported.setOnClickListener { confirmDelete(selectedDirection(screen)) }
        render()
    }

    // # Кодекс: изменения четырёх полей сохраняются сразу, независимо от загрузки PDF.
    private fun setupPresets(screen: FragmentDu61ImportBinding) {
        loadPresets(screen)
        screen.direction.setOnCheckedChangeListener { _, _ ->
            loadPresets(screen)
        }
        screen.addPreset.setOnClickListener {
            val direction = selectedDirection(screen)
            presets.add(Du61Preset())
            presetStore.save(direction, presets)
            val card = addPresetCard(screen, direction, presets.lastIndex)
            render()
            screen.presetList.doOnNextLayout {
                if (card.root.parent == screen.presetList) {
                    screen.presetScroll.smoothScrollTo(0, screen.presetList.top + card.root.top)
                }
            }
        }
    }

    private fun loadPresets(screen: FragmentDu61ImportBinding) {
        val direction = selectedDirection(screen)
        presets = presetStore.load(direction).toMutableList()
        screen.presetList.removeAllViews()
        presetCards.clear()
        for (index in presets.indices) addPresetCard(screen, direction, index)
        render()
    }

    private fun addPresetCard(
        screen: FragmentDu61ImportBinding,
        direction: Du61Direction,
        index: Int
    ): ItemDu61PresetBinding {
        val card = ItemDu61PresetBinding.inflate(layoutInflater, screen.presetList, false)
        val directionPresets = presets
        val preset = directionPresets[index]
        card.presetTitle.text = getString(R.string.du61_preset_title, index + 1)
        card.kmFrom.setText(preset.kmFrom)
        card.kmTo.setText(preset.kmTo)
        card.speedFrom.setText(preset.speedFrom)
        card.speedTo.setText(preset.speedTo)
        val fields = listOf(card.kmFrom, card.kmTo, card.speedFrom, card.speedTo)
        // # Кодекс: одинаковые поля разных пресетов получают собственный порядок клавиши «Далее».
        for (field in fields) field.id = View.generateViewId()
        for ((field, next) in fields.zipWithNext()) {
            field.nextFocusDownId = next.id
            field.nextFocusForwardId = next.id
        }
        for (field in fields) {
            field.doAfterTextChanged {
                if (directionPresets !== presets || binding !== screen) return@doAfterTextChanged
                directionPresets[index] = Du61Preset(
                    card.kmFrom.text.toString(), card.kmTo.text.toString(),
                    card.speedFrom.text.toString(), card.speedTo.text.toString()
                )
                presetStore.save(direction, directionPresets)
            }
        }
        card.applyPreset.setOnClickListener { showPreview(card, direction, directionPresets[index]) }
        card.deletePreset.setOnClickListener {
            confirmDeletePreset(screen, direction, index, directionPresets)
        }
        screen.presetList.addView(card.root)
        presetCards.add(card)
        return card
    }

    private fun chooseRouteForPdf(screen: FragmentDu61ImportBinding, previousDirection: Du61Direction? = null) {
        fun restoreDirection() {
            if (previousDirection != null) checkDirection(screen, previousDirection)
        }
        fun launchPicker(route: WarningEditorRoute) {
            directionBeforePdfReplacement = previousDirection
            pendingPdfRoute = route
            render()
            openPdf.launch(arrayOf("application/pdf"))
        }
        perform(R.string.du61_routes_failed, { routeDao.observeWarningEditorRoutes().first() }, onError = {
            showStatus(it)
            restoreDirection()
        }) { routes ->
            when (routes.size) {
                0 -> {
                    showStatus(getString(R.string.warning_editor_no_routes))
                    restoreDirection()
                }
                1 -> launchPicker(routes.single())
                else -> {
                    val counts = routes.groupingBy { it.title }.eachCount()
                    val labels = routes.map {
                        if (counts.getValue(it.title) == 1) it.title
                        else getString(R.string.warning_editor_duplicate_title, it.title, it.id)
                    }
                    dialog = AlertDialog.Builder(requireContext())
                        .setTitle(R.string.du61_choose_import_route)
                        .setItems(labels.toTypedArray()) { _, index -> launchPicker(routes[index]) }
                        .setNegativeButton(android.R.string.cancel) { _, _ -> restoreDirection() }
                        .setOnCancelListener { restoreDirection() }
                        .show()
                }
            }
        }
    }

    private fun readPdf(uri: Uri, route: WarningEditorRoute) {
        val context = requireContext().applicationContext
        rows = emptyList()
        loadedPdfRoute = null
        fileLabel = null
        fileDirection = null
        perform(R.string.du61_read_failed, {
            withContext(Dispatchers.IO) {
                val parsed = Du61PdfReader.read(context, uri)
                val name = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                }.getOrNull()
                parsed to name
            }
        }) { (parsed, name) ->
            rows = parsed
            loadedPdfRoute = route
            fileLabel = if (name == null) getString(R.string.du61_pdf_loaded)
                else getString(R.string.du61_file_selected, name)
            showStatus(getString(R.string.du61_rows_loaded, parsed.size))
            val screen = binding ?: return@perform
            val detected = Du61Parser.detectDirection(parsed)
            fileDirection = detected
            if (detected != null && detected != selectedDirection(screen)) {
                showDirectionMismatch(screen, detected, manuallyChanged = false)
            }
        }
    }

    // # Кодекс: после ручной смены предлагаем другой PDF или возвращаем направление текущего файла.
    private fun showDirectionMismatch(
        screen: FragmentDu61ImportBinding,
        detected: Du61Direction,
        manuallyChanged: Boolean
    ) {
        val message = if (detected == Du61Direction.EVEN) R.string.du61_direction_mismatch_even
            else R.string.du61_direction_mismatch_odd
        val builder = AlertDialog.Builder(requireContext())
            .setTitle(R.string.du61_direction_mismatch_title)
            .setMessage(message)
        if (manuallyChanged) {
            builder.setNegativeButton(R.string.du61_restore_pdf_direction) { _, _ ->
                checkDirection(screen, detected)
            }.setPositiveButton(R.string.du61_pick_another_pdf) { _, _ ->
                chooseRouteForPdf(screen, detected)
            }.setOnCancelListener {
                checkDirection(screen, detected)
            }
        } else {
            builder.setNegativeButton(R.string.du61_keep_direction, null)
                .setPositiveButton(R.string.du61_switch_direction) { _, _ -> checkDirection(screen, detected) }
        }
        dialog = builder.show()
    }

    private fun checkDirection(screen: FragmentDu61ImportBinding, direction: Du61Direction) {
        screen.direction.check(if (direction == Du61Direction.EVEN) R.id.du61Even else R.id.du61Odd)
    }

    // # Кодекс: выборка и удаление используют одно и то же выбранное направление.
    private fun selectedDirection(screen: FragmentDu61ImportBinding): Du61Direction =
        if (screen.direction.checkedRadioButtonId == R.id.du61Even) Du61Direction.EVEN else Du61Direction.ODD

    // # Кодекс: каждая выборка добавляется отдельной операцией после просмотра диапазонов.
    private fun showPreview(
        card: ItemDu61PresetBinding,
        direction: Du61Direction,
        preset: Du61Preset
    ) {
        val kmFrom = preset.kmFrom.toIntOrNull()
        val kmTo = preset.kmTo.toIntOrNull()
        // # Кодекс: проверяем километры в порядке выбранного направления.
        val kilometers = direction.kilometerRange(kmFrom, kmTo)
        if (kilometers == null) {
            val message = if (direction == Du61Direction.EVEN) R.string.du61_invalid_km
                else R.string.du61_invalid_km_odd
            showPresetStatus(card, getString(message))
            return
        }

        val speedFrom = preset.speedFrom.ifBlank { "1" }.toIntOrNull()
        val speedTo = preset.speedTo.ifBlank { "999" }.toIntOrNull()
        if (speedFrom == null || speedTo == null || speedFrom !in 1..999 || speedTo !in speedFrom..999) {
            showPresetStatus(card, getString(R.string.du61_invalid_speed))
            return
        }

        val selection = Du61Parser.select(rows, direction, kilometers, speedFrom..speedTo)
        val total = selection.matches.size + selection.pantographs.size
        val status = if (total == 0) getString(R.string.du61_no_matches, selection.unsupportedSpeeds)
            else getString(R.string.du61_matches, total, selection.unsupportedSpeeds)
        showPresetStatus(card, status)
        if (total == 0) return
        val track = loadedPdfRoute ?: return
        val routeId = track.id

        val items = selection.matches.map { match ->
            val limit = match.limit
            val item = getString(
                R.string.du61_preview_row, limit.start.km, limit.start.picket,
                limit.end.km, limit.end.picket, limit.speed, match.source.page, match.source.place
            )
            val label = getString(R.string.du61_row_number, match.rowNumber, item)
            if (match.speedFromSignalColumn) label + "\n" + getString(R.string.du61_speed_from_signal_column)
            else label
        } + selection.pantographs.map { match ->
            val item = getString(R.string.du61_preview_pantograph, match.point.km, match.point.picket, match.source.page)
            getString(R.string.du61_row_number, match.rowNumber, item)
        }
        val header = DialogDu61PreviewTitleBinding.inflate(layoutInflater).apply {
            routeTitle.text = track.title
            selectionStatus.isVisible = selection.unsupportedSpeeds > 0
            selectionStatus.text = status
        }
        dialog = AlertDialog.Builder(requireContext())
            .setCustomTitle(header.root)
            .setItems(items.toTypedArray(), null)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.du61_add) { _, _ ->
                perform(
                    R.string.du61_write_failed,
                    action = {
                        val routeCheck = checkImportRoute(direction, selection.matches, selection.pantographs, routeId)
                            ?: return@perform null
                        if (routeDao.getTrackTitle(routeId) == null) {
                            showPresetStatus(card, getString(R.string.du61_import_route_removed))
                            return@perform null
                        }
                        val imported = dbManager.insertDu61(
                            direction, routeCheck.limits, routeCheck.pantographs, routeId,
                        )
                        imported to routeCheck
                    },
                    onError = { showPresetStatus(card, it) }
                ) { result ->
                    val (imported, routeCheck) = result ?: return@perform
                    // # Кодекс: сохраняем поля пресета для следующего применения.
                    val permanentMatches = imported.matchingPermanentLimits
                    val saved = getString(R.string.du61_saved, imported.saved,
                        items.size - imported.saved - permanentMatches.size)
                    val gapNotice = routeCheck.gaps.takeIf { it.isNotEmpty() }?.let { addresses ->
                        getString(R.string.du61_mileage_gap, addresses.joinToString { address ->
                            getString(R.string.du61_address, address.kilometer, address.picket)
                        })
                    }
                    val permanentNotice = permanentMatches.takeIf { it.isNotEmpty() }?.let {
                        getString(R.string.du61_permanent_match_count, it.size)
                    }
                    val unresolvedNotice = routeCheck.unresolvedLimits.takeIf { it.isNotEmpty() }?.let { limits ->
                        getString(R.string.du61_unresolved_limits, limits.joinToString("\n") { limit ->
                            getString(R.string.du61_permanent_match_row, limit.start.km, limit.start.picket,
                                limit.end.km, limit.end.picket, limit.speed)
                        })
                    }
                    showPresetStatus(card, listOfNotNull(saved, permanentNotice, gapNotice, unresolvedNotice).joinToString("\n"))
                    if (permanentMatches.isNotEmpty()) showPermanentMatches(permanentMatches)
                }
            }
            .show()
    }

    private fun showPermanentMatches(matches: List<Du61Limit>) {
        val addresses = matches.joinToString("\n") { limit ->
            getString(R.string.du61_permanent_match_row, limit.start.km, limit.start.picket,
                limit.end.km, limit.end.picket, limit.speed)
        }
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.du61_permanent_match_title)
            .setMessage(getString(R.string.du61_permanent_match_message, addresses))
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private suspend fun checkImportRoute(
        direction: Du61Direction,
        matches: List<Du61Match>,
        pantographs: List<Du61Pantograph>,
        routeId: Int,
    ): ImportRouteCheck? {
        val context = requireContext()
        val track = routeDao.getTrack(routeId) ?: return ImportRouteCheck(emptyList(), emptyList())
        val profile = RouteWarningProfile.forTrack(track) ?: return ImportRouteCheck(
            matches.map { Du61LimitImport(it.limit) }, pantographs.map { Du61PantographImport(it.point) },
        )
        val file = checkNotNull(LongTrack.fileFor(context.filesDir, track.geoPoints))
        val distances = withContext(Dispatchers.IO) {
            val scope = currentCoroutineContext()
            LongTrack.read(file).warningDistances(scope::ensureActive)
        }
        val gaps = if (profile == RouteWarningProfile.PETERSBURG) {
            matches.asSequence().flatMap { sequenceOf(it.limit.start, it.limit.end) }
                .map { WarningAddress(it.km, it.picket) }.filter(distances::isInMileageGap).toSet()
        } else emptySet()
        val reverse = distances.reverseFor(direction == Du61Direction.ODD)
        val rowOrder = if (profile == RouteWarningProfile.BORZYA_KRASNOKAMENSK) {
            Du61SectionOrder(distances, reverse, Du61Parser.select(rows, direction, 1..9999, 1..999))
        } else null
        val selected = mutableListOf<Du61LimitImport>()
        val unresolved = mutableListOf<Du61Limit>()
        for ((rowNumber, rowMatches) in matches.groupBy { it.rowNumber }) {
            val limit = rowMatches.first().limit
            val (start, end) = limit
            val from = WarningAddress(start.km, start.picket)
            val to = WarningAddress(end.km, end.picket)
            val resetChoices = if (profile.mileageUsesSections) {
                distances.du61ResetRangeChoices(from, to, reverse)
            } else emptyList()
            if (resetChoices.isNotEmpty()) {
                val byBinding = resetChoices.associateBy { choice ->
                    val (first, last) = choice.sections
                    WarningRouteBinding(routeId, first, last.takeIf { it != first })
                }
                val options = byBinding.keys.toList()
                val title = limitSectionTitle(rowNumber, limit)
                val suggested = rowOrder?.suggest(rowNumber, options, { option ->
                    if (byBinding.getValue(option).reverseAddresses) end else start
                }, WarningRouteBinding::section)
                val binding = options.singleOrNull() ?: chooseWarningSection(profile, options, title, suggested)
                    ?: return null
                val reversed = byBinding.getValue(binding).reverseAddresses
                rowMatches.mapTo(selected) { Du61LimitImport(it.limit, binding, reverseAddresses = reversed) }
                continue
            }
            val candidates = if (profile == RouteWarningProfile.BORZYA_KRASNOKAMENSK)
                distances.repeatedAddressRangeSections(from, to, reverse) else null
            if (candidates != null) {
                if (candidates.isEmpty()) {
                    rowMatches.mapTo(unresolved) { it.limit }
                    rowMatches.mapTo(selected) { Du61LimitImport(it.limit) }
                    continue
                }
                val options = candidates.map {
                    WarningRouteBinding(routeId, it.start, it.finish.takeIf { finish -> finish != it.start })
                }
                val title = limitSectionTitle(rowNumber, limit)
                val suggested = rowOrder?.suggest(rowNumber, options, { start }, WarningRouteBinding::section)
                val binding = options.singleOrNull() ?: chooseWarningSection(profile, options, title, suggested)
                    ?: return null
                rowMatches.mapTo(selected) { Du61LimitImport(it.limit, binding) }
            } else if (distances.resolveRange(from, to, null, reverse) != null) {
                val startSection = distances.sectionsFor(from).single()
                val finishSection = distances.sectionsFor(to).single()
                val binding = WarningRouteBinding(routeId, startSection, finishSection)
                rowMatches.mapTo(selected) { Du61LimitImport(it.limit, resolvedSection = binding) }
            } else {
                if (profile == RouteWarningProfile.BORZYA_KRASNOKAMENSK) rowMatches.mapTo(unresolved) { it.limit }
                rowMatches.mapTo(selected) { Du61LimitImport(it.limit) }
            }
        }
        val selectedPantographs = mutableListOf<Du61PantographImport>()
        for (match in pantographs) {
            val point = match.point
            val sections = distances.sectionsFor(WarningAddress(point.km, point.picket))
            if (sections.isEmpty()) {
                selectedPantographs.add(Du61PantographImport(point))
                continue
            }
            val options = sections.map { WarningRouteBinding(routeId, it) }
            val title = getString(R.string.du61_row_number, match.rowNumber,
                getString(R.string.du61_choose_pantograph_section, point.km, point.picket))
            val suggested = rowOrder?.suggest(match.rowNumber, options, { point }, WarningRouteBinding::section)
            val binding = options.singleOrNull()
                ?: chooseWarningSection(profile, options, title, suggested) ?: return null
            selectedPantographs.add(Du61PantographImport(point, binding))
        }
        return ImportRouteCheck(selected, selectedPantographs, gaps, unresolved)
    }

    private fun limitSectionTitle(rowNumber: Int, limit: Du61Limit): String =
        getString(R.string.du61_row_number, rowNumber,
            getString(R.string.du61_choose_limit_section, limit.start.km, limit.start.picket,
                limit.end.km, limit.end.picket, limit.speed))

    private fun showPresetStatus(card: ItemDu61PresetBinding, text: String) {
        card.presetStatus.text = text
        card.presetStatus.isVisible = text.isNotEmpty()
    }

    // # Кодекс: меняем только пресеты выбранного направления, базу предупреждений не открываем.
    private fun confirmDeletePreset(
        screen: FragmentDu61ImportBinding,
        direction: Du61Direction,
        index: Int,
        directionPresets: List<Du61Preset>
    ) {
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.du61_delete_preset)
            .setMessage(getString(R.string.du61_delete_preset_prompt, index + 1))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.du61_delete_preset) { _, _ ->
                if (busy || binding !== screen || presets !== directionPresets) return@setPositiveButton
                val remaining = directionPresets.toMutableList().apply { removeAt(index) }
                presetStore.save(direction, remaining)
                loadPresets(screen)
            }
            .show()
    }

    private fun confirmDelete(direction: Du61Direction) {
        val message = if (direction == Du61Direction.EVEN) R.string.du61_delete_prompt_even
            else R.string.du61_delete_prompt_odd
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.du61_delete)
            .setMessage(message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.du61_confirm_delete) { _, _ ->
                perform(R.string.du61_write_failed, { dbManager.deleteDu61(direction) }) { deleted ->
                    showStatus(getString(R.string.du61_deleted, deleted))
                }
            }
            .show()
    }

    private fun <T> perform(
        @StringRes errorMessage: Int,
        action: suspend () -> T,
        onError: (String) -> Unit = ::showStatus,
        done: (T) -> Unit
    ) {
        if (busy) return
        busy = true
        render()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                done(action())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Du61ImportFragment", "Операция с предупреждениями ДУ-61 не завершилась", e)
                onError(getString(errorMessage))
            } finally {
                busy = false
                render()
            }
        }
    }

    private fun showStatus(text: String) {
        binding?.status?.text = text
    }

    private fun render() {
        val screen = binding ?: return
        screen.fileName.text = fileLabel ?: getString(R.string.du61_no_file)
        val route = pendingPdfRoute ?: loadedPdfRoute
        screen.importRouteName.isVisible = route != null
        screen.importRouteName.text = route?.let { getString(R.string.du61_preview_for_route, it.title) }
        screen.progress.isVisible = busy
        // # Кодекс: не меняем направление, пока приложение читает PDF или обновляет базу.
        screen.du61Even.isEnabled = !busy
        screen.du61Odd.isEnabled = !busy
        screen.selectPdf.isEnabled = !busy
        screen.addPreset.isEnabled = !busy
        for (card in presetCards) {
            card.applyPreset.isEnabled = !busy && rows.isNotEmpty()
            card.deletePreset.isEnabled = !busy
        }
        screen.deleteImported.isEnabled = !busy
    }

    private companion object {
        const val STATE_PENDING_ROUTE_ID = "du61_pending_route_id"
        const val STATE_PENDING_ROUTE_TITLE = "du61_pending_route_title"
        const val STATE_PREVIOUS_DIRECTION = "du61_previous_direction"
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        presetCards.clear()
        binding = null
        super.onDestroyView()
    }
}
