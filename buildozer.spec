[app]

title = Калькулятор с ИИ
package.name = calculator
package.domain = org.n8299903droid
source.dir = .
source.include_exts = py,kv,png,jpg,jpeg,webp,atlas
version = 1.1.1
requirements = python3==3.12.9,hostpython3==3.12.9,kivy,plyer
orientation = portrait
fullscreen = 0
android.api = 33
android.minapi = 26
android.ndk = 25b
android.archs = arm64-v8a
android.permissions = INTERNET
android.extra_manifest_application_arguments = .github/android/extra_manifest_application_arguments.xml
android.accept_sdk_license = True
p4a.branch = master

[buildozer]
log_level = 2
warn_on_root = 1
