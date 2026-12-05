plugins { id("com.android.application") }
android {
  namespace = "ir.tipax.receiverbridge"
  compileSdk = 35
  defaultConfig {
    applicationId = "ir.tipax.receiverbridge"
    minSdk = 26
    targetSdk = 34
    versionCode = 3
    versionName = "1.3.0"
  }
  buildTypes { release { isMinifyEnabled = false } }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}
