(ns fun-bucket.-base.secret.impl.windows
  "The PowerShell that reads a generic credential from Windows Credential
   Manager (CredRead); runs as powershell.exe, natively or from WSL."
  (:require [clojure.string :as str]))

(def variable
  "Holds the credential's name: the script reads it from the environment,
   so the name is never PowerShell text, whatever quotes it holds."
  "FUN_BUCKET_CREDENTIAL")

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

(def script
  (str "$ErrorActionPreference = 'Stop'\n"
       reader
       "$target = $env:" variable "\n"
       "$secret = [FunBucketCredential]::Read($target)\n"
       "if ($null -eq $secret) { [Console]::Error.WriteLine('no generic credential named ' + $target); exit 1 }\n"
       "[Console]::Out.Write($secret)\n"))

(defn environment
  "The name for the script, and WSLENV extended so it reaches powershell.exe from WSL."
  {:malli/schema [:=> [:cat :string [:maybe :string]] [:map-of :string :string]]}
  [target wslenv]
  {variable target
   "WSLENV" (str/join ":" (remove str/blank? [wslenv variable]))})
