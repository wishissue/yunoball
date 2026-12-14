package app.yunoball;

import java.io.*;

/** Saves the reason for a crash so the next launch can offer to share it. */
class CrashLog implements Thread.UncaughtExceptionHandler {
  static String ver = "?";
  final File f; final Thread.UncaughtExceptionHandler next;
  CrashLog(File f, Thread.UncaughtExceptionHandler next) { this.f = f; this.next = next; }
  public void uncaughtException(Thread t, Throwable e) {
    try { PrintWriter w = new PrintWriter(f); w.println("Yunoball " + ver + ", Android " + android.os.Build.VERSION.RELEASE + ", " + android.os.Build.MODEL); e.printStackTrace(w); w.close(); } catch (Throwable x) { }
    if (next != null) next.uncaughtException(t, e);
  }
}
