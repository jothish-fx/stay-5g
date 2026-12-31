# Runs in another process, as the phone's shell user.
-keep class fx.stay5g.network.ShellService { *; }

# app_process starts this by name. Nothing in the app calls it.
-keep class fx.stay5g.network.selfhost.ServerMain { public static void main(java.lang.String[]); }

# A server started by one version of the app sends this to the next one, which looks the class up by name.
-keep class fx.stay5g.network.selfhost.BinderCarrier { *; }
