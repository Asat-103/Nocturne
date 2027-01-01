package chat.simplex.common.platform

/** Minimal ABI bridge for the pinned SimpleX v7.1.10 native library. */
object CoreKt {
    init { System.loadLibrary("app-lib") }

    @JvmStatic external fun initHS()
    @JvmStatic external fun chatValidName(name: String): String?
    @JvmStatic external fun chatMigrateInit(dbPath: String, dbKey: String, confirm: String): Array<Any?>
    @JvmStatic external fun chatSendCmdRetry(ctrl: Long, command: String, retryNum: Int): String
    @JvmStatic external fun chatRecvMsgWait(ctrl: Long, timeoutMicros: Int): String?
    @JvmStatic external fun chatCloseStore(ctrl: Long): String?
}
