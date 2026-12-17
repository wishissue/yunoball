package app.yunoball;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Tells, before Android is asked, whether a downloaded APK is signed with a key the installed copy won't accept. */
final class Signer {
  private Signer() {}

  /** Thrown to stop an install. The person is told by a dialog, not by the usual "failed" message. */
  static final class Changed extends Exception {
    Changed() { super("signed with a different key than your installed copy"); }
  }

  /** Warnings waiting for a screen to show them: {app name, installed package, "self" or ""}. */
  static final ConcurrentLinkedQueue<String[]> waiting = new ConcurrentLinkedQueue<String[]>();

  @SuppressWarnings("deprecation")
  static boolean blocks(PackageManager pm, String pkg, String apkPath) {
    int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    PackageInfo now, next;
    try { now = pm.getPackageInfo(pkg, flags); } catch (PackageManager.NameNotFoundException e) { return false; }
    next = pm.getPackageArchiveInfo(apkPath, flags);
    if (Build.VERSION.SDK_INT >= 28 && next != null) {
      SigningInfo a = now.signingInfo, b = next.signingInfo;
      if (a != null && b != null) {
        Set<String> apk = hashes(b.getApkContentsSigners());
        return differs(hashes(a.getApkContentsSigners()), apk, b.hasMultipleSigners() ? apk : hashes(b.getSigningCertificateHistory()));
      }
    }
    // Below Android 9, or a phone that can't read SigningInfo from a file: compare the classic signatures, both sides the same way.
    try { now = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES); } catch (PackageManager.NameNotFoundException e) { return false; }
    next = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES);
    if (next == null) return false;
    Set<String> apk = hashes(next.signatures);
    return differs(hashes(now.signatures), apk, apk);
  }

  /**
   * installed: who signs the copy on the phone now. apk: who signs the download. history: every certificate the download
   * proves it descends from, so a developer's proper key rotation is not flagged. Unreadable means no verdict: Android decides.
   */
  static boolean differs(Set<String> installed, Set<String> apk, Set<String> history) {
    if (installed.isEmpty() || apk.isEmpty()) return false;
    if (installed.equals(apk)) return false;
    return !(installed.size() == 1 && apk.size() == 1 && history.containsAll(installed));
  }

  static Set<String> hashes(Signature[] sigs) {
    if (sigs == null || sigs.length == 0) return Collections.emptySet();
    Set<String> out = new HashSet<String>();
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      for (Signature s : sigs) {
        StringBuilder h = new StringBuilder();
        for (byte x : md.digest(s.toByteArray())) h.append(String.format(Locale.US, "%02x", x));
        out.add(h.toString());
      }
    } catch (java.security.NoSuchAlgorithmException e) { return Collections.emptySet(); }
    return out;
  }
}
