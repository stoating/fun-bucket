(ns fun-bucket.-base.secret.impl.windows
  "The PowerShell that reads a generic credential from Windows Credential
   Manager (CredRead); runs as powershell.exe, natively or from WSL."
  (:require [clojure.string :as str]))

(def ^:private reader
  "Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class FunBucketCredential {
  [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
  struct CREDENTIAL {
    public int Flags; public int Type; public string TargetName; public string Comment;
    public System.Runtime.InteropServices.ComTypes.FILETIME LastWritten;
    public int CredentialBlobSize; public IntPtr CredentialBlob; public int Persist;
    public int AttributeCount; public IntPtr Attributes; public string TargetAlias; public string UserName;
  }
  [DllImport(\"advapi32.dll\", CharSet = CharSet.Unicode, SetLastError = true)]
  static extern bool CredRead(string target, int type, int flags, out IntPtr credential);
  [DllImport(\"advapi32.dll\")]
  static extern void CredFree(IntPtr credential);
  public static string Read(string target) {
    IntPtr pointer;
    if (!CredRead(target, 1, 0, out pointer)) { return null; }
    try {
      var credential = (CREDENTIAL)Marshal.PtrToStructure(pointer, typeof(CREDENTIAL));
      return Marshal.PtrToStringUni(credential.CredentialBlob, credential.CredentialBlobSize / 2);
    } finally { CredFree(pointer); }
  }
}
'@
")

(defn- quoted
  "A PowerShell single-quoted string: ' doubled."
  [text]
  (str "'" (str/replace text "'" "''") "'"))

(defn script [target]
  (str "$ErrorActionPreference = 'Stop'\n"
       reader
       "$secret = [FunBucketCredential]::Read(" (quoted target) ")\n"
       "if ($null -eq $secret) { [Console]::Error.WriteLine('no generic credential named ' + " (quoted target) "); exit 1 }\n"
       "[Console]::Out.Write($secret)\n"))
