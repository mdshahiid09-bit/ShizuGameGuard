package dev.shizugameguard.app.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import dev.shizugameguard.app.BuildConfig
import dev.shizugameguard.app.IShizuGuardService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

sealed interface ShizukuState {
    data object NotInstalled : ShizukuState
    data object NotRunning : ShizukuState
    data object PermissionRequired : ShizukuState
    data object BindingService : ShizukuState
    data class Ready(val uid: Int, val shizukuVersion: Int) : ShizukuState
    data class Error(val message: String) : ShizukuState
}

/**
 * Manages Shizuku binder availability, runtime permission, and UserService IPC binding.
 */
class ShizukuManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE_SHIZUKU = 1001
    }

    private val _state = MutableStateFlow<ShizukuState>(ShizukuState.NotRunning)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    @Volatile
    private var service: IShizuGuardService? = null

    private var isBound = false

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(context.packageName, ShizuGuardUserService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("shizuguard_svc")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val stub = IShizuGuardService.Stub.asInterface(binder)
            service = stub
            isBound = stub != null
            if (stub != null) {
                val uid = runCatching { stub.uid }.getOrDefault(-1)
                val version = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
                _state.value = ShizukuState.Ready(uid = uid, shizukuVersion = version)
            } else {
                _state.value = ShizukuState.Error("Failed to bind Shizuku UserService")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            isBound = false
            refreshState()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        isBound = false
        _state.value = ShizukuState.NotRunning
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindServiceIfNeeded()
                } else {
                    _state.value = ShizukuState.PermissionRequired
                }
            }
        }

    fun startListening() {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshState()
    }

    fun stopListening() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        if (isBound) {
            runCatching { Shizuku.unbindUserService(userServiceArgs, serviceConnection, true) }
            isBound = false
            service = null
        }
    }

    fun refreshState() {
        if (!isShizukuInstalled()) {
            _state.value = ShizukuState.NotInstalled
            return
        }
        if (!Shizuku.pingBinder()) {
            _state.value = ShizukuState.NotRunning
            return
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (!granted) {
            _state.value = ShizukuState.PermissionRequired
            return
        }
        if (service != null) {
            val uid = runCatching { service?.uid ?: -1 }.getOrDefault(-1)
            if (uid >= 0) {
                _state.value = ShizukuState.Ready(
                    uid = uid,
                    shizukuVersion = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
                )
                return
            }
        }
        bindServiceIfNeeded()
    }

    fun requestPermission() {
        if (!Shizuku.pingBinder()) {
            refreshState()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindServiceIfNeeded()
        } else {
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
        }
    }

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    private fun bindServiceIfNeeded() {
        if (service != null) return
        _state.value = ShizukuState.BindingService
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure { err ->
            _state.value = ShizukuState.Error(err.message ?: "Unable to bind UserService")
        }
    }

    fun getService(): IShizuGuardService? = service
}
