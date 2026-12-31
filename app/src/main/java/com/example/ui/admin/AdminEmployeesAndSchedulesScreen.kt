package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HolidayVillage
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.data.Karyawan
import com.example.data.MAX_EMPLOYEE_CAPACITY
import com.example.data.Pengguna
import com.example.data.UiState
import com.example.data.UserRole
import com.example.data.WibTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HdTaniBrandHeader
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PaleMint
import com.example.ui.theme.StatusAbsentBg
import com.example.ui.theme.StatusAbsentFg
import com.example.ui.theme.StatusLateBg
import com.example.ui.theme.StatusLateFg
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentFg

@Composable
fun AdminEmployeesAndAccountsScreen(
    viewModel: AdminViewModel,
    modifier: Modifier = Modifier
) {
    val employeesState by viewModel.employeesState.collectAsStateWithLifecycle()
    val usersState by viewModel.usersState.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingEmployee by remember { mutableStateOf<Karyawan?>(null) }
    var deletingEmployee by remember { mutableStateOf<Karyawan?>(null) }
    var editingAccount by remember { mutableStateOf<Pengguna?>(null) }
    var deletingAccount by remember { mutableStateOf<Pengguna?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val allEmployees = (employeesState as? UiState.Success)?.data ?: emptyList()
    val allUsers = (usersState as? UiState.Success)?.data ?: emptyList()
    val atCapacity = allEmployees.size >= MAX_EMPLOYEE_CAPACITY

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        HdTaniBrandHeader(
            subtitle = "Kelola Karyawan & Akun (Maks $MAX_EMPLOYEE_CAPACITY)",
            trailingContent = {
                if (selectedTab == 0) {
                    Button(
                        onClick = { showAddDialog = true },
                        enabled = !atCapacity,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        modifier = Modifier.testTag("add_employee_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (atCapacity) "Penuh" else "Tambah")
                    }
                }
            }
        )
        Spacer(Modifier.height(10.dp))

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Karyawan (${allEmployees.size}/$MAX_EMPLOYEE_CAPACITY)") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Akun Google (${allUsers.size})") })
        }
        Spacer(Modifier.height(12.dp))

        if (selectedTab == 0) {
            // Capacity indicator strip
            Surface(
                color = if (atCapacity) StatusLateBg else PaleMint.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (atCapacity) "Kapasitas maksimal tercapai" else "Kapasitas Karyawan HD TANI",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (atCapacity) StatusLateFg else ForestGreen
                    )
                    Text(
                        text = "${allEmployees.size} / $MAX_EMPLOYEE_CAPACITY orang",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                        color = if (atCapacity) StatusLateFg else ForestGreen
                    )
                }
            }

            when (val s = employeesState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is UiState.Error -> EmptyStateCard(Icons.Default.Groups, "Gagal Memuat Karyawan", s.message)
                is UiState.Success -> {
                    if (s.data.isEmpty()) {
                        EmptyStateCard(
                            Icons.Default.Groups,
                            "Belum Ada Karyawan",
                            "Tekan tombol Tambah untuk mendaftarkan data hingga $MAX_EMPLOYEE_CAPACITY karyawan HD TANI beserta jadwal kerja masing-masing."
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(s.data, key = { it.id }) { emp ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(emp.fullName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${emp.employeeCode} • ${emp.position}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ForestGreen
                                            )
                                            Text(
                                                emp.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "Jadwal: ${emp.workStartTime}-${emp.workEndTime} WIB • Tol ${emp.lateToleranceMinutes}m • ${if (emp.userId.isNotBlank()) "Terhubung ✓" else "Belum taut akun"}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { editingEmployee = emp }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Ubah karyawan")
                                        }
                                        IconButton(onClick = { deletingEmployee = emp }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Hapus karyawan", tint = StatusAbsentFg)
                                        }
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        } else {
            when (val s = usersState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is UiState.Error -> EmptyStateCard(Icons.Default.AdminPanelSettings, "Gagal Memuat Akun", s.message)
                is UiState.Success -> {
                    if (s.data.isEmpty()) {
                        EmptyStateCard(
                            Icons.Default.AdminPanelSettings,
                            "Belum Ada Akun Google",
                            "Akun karyawan akan muncul di sini setelah mereka masuk pertama kali dengan Google."
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(s.data, key = { it.uid }) { user ->
                                val isAdm = user.role == UserRole.ADMIN.name
                                val isOwner = user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                                Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                if (!user.employeeCode.isNullOrBlank() || !user.position.isNullOrBlank()) {
                                                    Text(
                                                        listOfNotNull(
                                                            user.employeeCode?.takeIf { it.isNotBlank() },
                                                            user.position?.takeIf { it.isNotBlank() }
                                                        ).joinToString(" • "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ForestGreen
                                                    )
                                                }
                                                if (!user.phone.isNullOrBlank()) {
                                                    Text(
                                                        user.phone,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { editingAccount = user },
                                                modifier = Modifier.testTag("edit_account_${user.uid}")
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = "Ubah akun ${user.displayName}")
                                            }
                                            if (!isOwner) {
                                                IconButton(
                                                    onClick = { deletingAccount = user },
                                                    modifier = Modifier.testTag("delete_account_${user.uid}")
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Hapus akun ${user.displayName}", tint = StatusAbsentFg)
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(
                                                    color = if (isAdm) StatusPresentBg else PaleMint.copy(alpha = 0.5f),
                                                    shape = RoundedCornerShape(50)
                                                ) {
                                                    Text(
                                                        text = when {
                                                            isOwner -> "PEMILIK UTAMA"
                                                            isAdm -> "ADMIN"
                                                            else -> "KARYAWAN"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = StatusPresentFg,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                                Surface(
                                                    color = if (user.active) StatusPresentBg else StatusAbsentBg,
                                                    shape = RoundedCornerShape(50)
                                                ) {
                                                    Text(
                                                        text = if (user.active) "AKTIF" else "NONAKTIF",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = if (user.active) StatusPresentFg else StatusAbsentFg,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            if (!isOwner) {
                                                Switch(
                                                    checked = isAdm,
                                                    onCheckedChange = { checked -> viewModel.toggleUserAdmin(user, checked) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingEmployee != null) {
        EmployeeFormDialog(
            existing = editingEmployee,
            users = allUsers,
            isBusy = isBusy,
            onDismiss = {
                showAddDialog = false
                editingEmployee = null
            },
            onSave = { uid, code, name, email, phone, pos, dept, active, start, end, tol, days ->
                viewModel.saveEmployee(
                    existingId = editingEmployee?.id,
                    userId = uid,
                    employeeCode = code,
                    fullName = name,
                    email = email,
                    phone = phone,
                    position = pos,
                    department = dept,
                    active = active,
                    workStartTime = start,
                    workEndTime = end,
                    lateToleranceMinutes = tol,
                    workDays = days,
                    onDone = {
                        showAddDialog = false
                        editingEmployee = null
                    }
                )
            }
        )
    }

    editingAccount?.let { account ->
        AccountEditDialog(
            account = account,
            isBusy = isBusy,
            onDismiss = { editingAccount = null },
            onSave = { name, code, pos, phone, isAdm, active ->
                viewModel.updateUserAccount(
                    target = account,
                    displayName = name,
                    employeeCode = code,
                    position = pos,
                    phone = phone,
                    makeAdmin = isAdm,
                    active = active,
                    onDone = { editingAccount = null }
                )
            }
        )
    }

    deletingEmployee?.let { emp ->
        AlertDialog(
            onDismissRequest = { deletingEmployee = null },
            title = { Text("Hapus Data Karyawan?") },
            text = { Text("Data karyawan ${emp.fullName} (${emp.employeeCode}) akan dihapus dari daftar master. Aktivitas ini dicatat di Log Audit.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteEmployee(emp)
                        deletingEmployee = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusAbsentFg)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingEmployee = null }) { Text("Batal") }
            }
        )
    }

    deletingAccount?.let { acc ->
        AlertDialog(
            onDismissRequest = { deletingAccount = null },
            title = { Text("Hapus Akun Karyawan?") },
            text = {
                Text("Akun ${acc.displayName} (${acc.email}) akan dihapus dari sistem, hak akses admin dicabut bila ada, dan tautan data karyawan akan dilepas. Tindakan ini dicatat di Log Audit.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteUserAccount(acc) { deletingAccount = null }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusAbsentFg),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) { Text(if (isBusy) "Menghapus..." else "Hapus Akun") }
            },
            dismissButton = {
                TextButton(onClick = { deletingAccount = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun AccountEditDialog(
    account: Pengguna,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean, Boolean) -> Unit
) {
    val isOwner = account.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
    var displayName by remember(account.uid) { mutableStateOf(account.displayName) }
    var employeeCode by remember(account.uid) { mutableStateOf(account.employeeCode.orEmpty()) }
    var position by remember(account.uid) { mutableStateOf(account.position.orEmpty()) }
    var phone by remember(account.uid) { mutableStateOf(account.phone.orEmpty()) }
    var isAdmin by remember(account.uid) { mutableStateOf(account.role == UserRole.ADMIN.name) }
    var active by remember(account.uid) { mutableStateOf(account.active) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ubah Akun Karyawan", style = MaterialTheme.typography.titleLarge)
                        Text(account.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(100) },
                    label = { Text("Nama Tampil") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_account_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = employeeCode,
                        onValueChange = { employeeCode = it.take(40) },
                        label = { Text("Kode") },
                        singleLine = true,
                        modifier = Modifier.weight(0.42f)
                    )
                    OutlinedTextField(
                        value = position,
                        onValueChange = { position = it.take(80) },
                        label = { Text("Jabatan") },
                        singleLine = true,
                        modifier = Modifier.weight(0.58f)
                    )
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(30) },
                    label = { Text("No. HP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hak Akses Admin")
                    Switch(
                        checked = if (isOwner) true else isAdmin,
                        onCheckedChange = { if (!isOwner) isAdmin = it },
                        enabled = !isOwner
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Akun Aktif")
                    Switch(
                        checked = if (isOwner) true else active,
                        onCheckedChange = { if (!isOwner) active = it },
                        enabled = !isOwner
                    )
                }

                if (isOwner) {
                    Text(
                        text = "Peran & status pemilik utama tidak dapat dinonaktifkan.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { onSave(displayName, employeeCode, position, phone, isAdmin, active) },
                    enabled = !isBusy && displayName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_account_button")
                ) {
                    Text(if (isBusy) "Menyimpan..." else "Simpan Perubahan Akun")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmployeeFormDialog(
    existing: Karyawan?,
    users: List<Pengguna>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, Boolean, String, String, Int, List<Int>) -> Unit
) {
    var code by remember { mutableStateOf(existing?.employeeCode ?: "HDT-001") }
    var fullName by remember { mutableStateOf(existing?.fullName.orEmpty()) }
    var email by remember { mutableStateOf(existing?.email.orEmpty()) }
    var phone by remember { mutableStateOf(existing?.phone.orEmpty()) }
    var position by remember { mutableStateOf(existing?.position ?: "Staf Operasional") }
    var department by remember { mutableStateOf(existing?.department.orEmpty()) }
    var linkedUid by remember { mutableStateOf(existing?.userId.orEmpty()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var startTime by remember { mutableStateOf(existing?.workStartTime ?: "08:00") }
    var endTime by remember { mutableStateOf(existing?.workEndTime ?: "17:00") }
    var toleranceText by remember { mutableStateOf((existing?.lateToleranceMinutes ?: 15L).toString()) }
    var workDays by remember { mutableStateOf((existing?.workDays ?: listOf(1L, 2L, 3L, 4L, 5L, 6L)).map { it.toInt() }.toSet()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (existing == null) "Tambah Karyawan" else "Ubah Karyawan", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Tutup") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(code, { code = it.take(40) }, label = { Text("Kode") }, singleLine = true, modifier = Modifier.weight(0.4f))
                    OutlinedTextField(fullName, { fullName = it.take(100) }, label = { Text("Nama Lengkap") }, singleLine = true, modifier = Modifier.weight(0.6f))
                }
                OutlinedTextField(email, { email = it.take(120) }, label = { Text("Email Google Karyawan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(position, { position = it.take(80) }, label = { Text("Jabatan") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(phone, { phone = it.take(30) }, label = { Text("No. HP") }, singleLine = true, modifier = Modifier.weight(1f))
                }

                if (users.isNotEmpty()) {
                    Text("Tautkan ke Akun Google Terdaftar:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        users.forEach { u ->
                            FilterChip(
                                selected = linkedUid == u.uid,
                                onClick = {
                                    linkedUid = u.uid
                                    if (email.isBlank()) email = u.email
                                    if (fullName.isBlank()) fullName = u.displayName
                                },
                                label = { Text(u.displayName.take(18), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(startTime, { startTime = it.take(5) }, label = { Text("Masuk (HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(endTime, { endTime = it.take(5) }, label = { Text("Pulang (HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(toleranceText, { toleranceText = it.filter(Char::isDigit).take(3) }, label = { Text("Tol (mnt)") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }

                Text("Hari Kerja", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { d ->
                        FilterChip(
                            selected = workDays.contains(d),
                            onClick = {
                                workDays = if (workDays.contains(d) && workDays.size > 1) workDays - d else workDays + d
                            },
                            label = { Text(WibTimeUtils.dayLabel(d), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Status Aktif")
                    Switch(checked = active, onCheckedChange = { active = it })
                }

                Button(
                    onClick = {
                        onSave(
                            linkedUid, code, fullName, email, phone, position, department,
                            active, startTime, endTime, toleranceText.toIntOrNull() ?: 15, workDays.toList()
                        )
                    },
                    enabled = !isBusy && fullName.isNotBlank() && email.contains("@") && code.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(if (isBusy) "Menyimpan..." else "Simpan Data Karyawan")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSchedulesAndHolidaysScreen(
    viewModel: AdminViewModel,
    modifier: Modifier = Modifier
) {
    val schedulesState by viewModel.schedulesState.collectAsStateWithLifecycle()
    val holidaysState by viewModel.holidaysState.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()

    val defaultSched = (schedulesState as? UiState.Success)?.data?.firstOrNull { it.scope == "DEFAULT" }
    var label by remember(defaultSched?.label) { mutableStateOf(defaultSched?.label ?: "Jadwal Standar HD TANI") }
    var startTime by remember(defaultSched?.startTime) { mutableStateOf(defaultSched?.startTime ?: "08:00") }
    var endTime by remember(defaultSched?.endTime) { mutableStateOf(defaultSched?.endTime ?: "17:00") }
    var tolerance by remember(defaultSched?.lateToleranceMinutes) { mutableStateOf((defaultSched?.lateToleranceMinutes ?: 15L).toString()) }
    var workDays by remember(defaultSched?.workDays) {
        mutableStateOf((defaultSched?.workDays ?: listOf(1L, 2L, 3L, 4L, 5L, 6L)).map { it.toInt() }.toSet())
    }

    var holDate by remember { mutableStateOf(WibTimeUtils.formatDateKey()) }
    var holName by remember { mutableStateOf("") }
    var holDesc by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { HdTaniBrandHeader(subtitle = "Pengaturan Jam Kerja & Hari Libur") }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = ForestGreen)
                        Spacer(Modifier.width(8.dp))
                        Text("Jadwal Kerja Standar (WIB)", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(label, { label = it.take(100) }, label = { Text("Nama Jadwal") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(startTime, { startTime = it.take(5) }, label = { Text("Jam Masuk") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(endTime, { endTime = it.take(5) }, label = { Text("Jam Pulang") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(tolerance, { tolerance = it.filter(Char::isDigit).take(3) }, label = { Text("Toleransi (m)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Text("Hari Kerja Aktif", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..7).forEach { d ->
                            FilterChip(
                                selected = workDays.contains(d),
                                onClick = {
                                    workDays = if (workDays.contains(d) && workDays.size > 1) workDays - d else workDays + d
                                },
                                label = { Text(WibTimeUtils.dayLabel(d), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            viewModel.saveDefaultSchedule(label, startTime, endTime, tolerance.toIntOrNull() ?: 15, workDays.toList())
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("Simpan Jadwal Standar") }
                }
            }
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.HolidayVillage, contentDescription = null, tint = ForestGreen)
                        Spacer(Modifier.width(8.dp))
                        Text("Tambah Hari Libur Perusahaan", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(holDate, { holDate = it.take(10) }, label = { Text("Tanggal (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(holName, { holName = it.take(100) }, label = { Text("Nama Libur") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(holDesc, { holDesc = it.take(200) }, label = { Text("Keterangan (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = {
                            viewModel.addHoliday(holDate, holName, holDesc) {
                                holName = ""
                                holDesc = ""
                            }
                        },
                        enabled = !isBusy && holName.isNotBlank() && WibTimeUtils.isValidDateKey(holDate),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Tambahkan Hari Libur") }
                }
            }
        }

        val holidays = (holidaysState as? UiState.Success)?.data ?: emptyList()
        items(holidays, key = { it.id }) { h ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(h.name, style = MaterialTheme.typography.titleSmall)
                        Text(WibTimeUtils.formatDateDisplay(h.dateKey), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = ForestGreen)
                        if (!h.description.isNullOrBlank()) Text(h.description, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { viewModel.deleteHoliday(h) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus hari libur")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
