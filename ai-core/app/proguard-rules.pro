# AI Core proguard rules.
# Keep model/provider DTOs if/when serialization reflection is used.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Ktor/OkHttp/serialization keep rules are provided by libraries; add app-specific rules here as needed.
# Never ship secrets; API keys are user-provided at runtime and stored via encrypted storage.
