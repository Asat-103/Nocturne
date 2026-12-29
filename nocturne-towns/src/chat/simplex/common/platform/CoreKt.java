package chat.simplex.common.platform;
/** Minimal declaration matching the official SimpleX JNI exports, pinned v7.1.10 APK. */
public final class CoreKt {
 private CoreKt(){}
 static {System.loadLibrary("app-lib");}
 public static native void initHS();
 public static native String chatValidName(String name);
 public static native Object[] chatMigrateInit(String dbPath,String dbKey,String confirm);
 public static native String chatSendCmdRetry(long ctrl,String command,int retryNum);
 public static native String chatRecvMsgWait(long ctrl,int timeoutMicros);
 public static native String chatCloseStore(long ctrl);
}
