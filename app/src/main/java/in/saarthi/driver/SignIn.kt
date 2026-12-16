package `in`.saarthi.driver

import android.app.Activity
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

val berry = Color(0xFFB51038)
val plum = Color(0xFF2B183A)
val secondary = Color(0xFF615A6B)
val gradient = Brush.horizontalGradient(listOf(Color(0xFFC31236),plum))

@Composable
fun SignInGate(activity: Activity, model: SignInModel = viewModel(), content: @Composable (String,String,()->Unit)->Unit) {
    val session = model.session
    if (session != null) {
        key(session.uid) { content(session.uid, session.label, model::signOut) }
        return
    }
    val testing = BuildConfig.TEST_PHONE
    val otp = if (testing) model.testCodeStep else model.verification != null
    val phoneEnabled = (testing || model.configured) && !model.busy
    val focus = LocalFocusManager.current
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_START) {
        model.resumeVerification(activity)
    }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(model.resendAt) {
        do {
            seconds = ((model.resendAt - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0).toInt()
            if (seconds > 0) delay(1000)
        } while (seconds > 0)
    }
    val submit = {
        focus.clearFocus()
        if (testing) model.continueTest()
        else if (otp) model.verify() else model.send(activity)
    }
    BackHandler(otp) { if(!model.busy) model.editNumber() }
    BoxWithConstraints(Modifier.fillMaxSize().background(gradient).imePadding()) {
        val height = maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=28.dp,vertical=28.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Navigation,null,Modifier.size(25.dp),tint=white)
                    Spacer(Modifier.width(8.dp))
                    Label("SaarthiOS",19,white,700)
                }
                Spacer(Modifier.height(38.dp))
                Label(if(!otp) "Welcome back" else if(testing) "Enter OTP" else "Check your phone",32,white,700)
                Spacer(Modifier.height(6.dp))
                Label(if(otp && testing) "Enter your six-digit code to sign in." else if(otp) "Enter the six-digit verification code." else "Sign in to your driver account.",16,white,400)
            }
            Column(Modifier.fillMaxWidth().heightIn(min=(height-175.dp).coerceAtLeast(0.dp))
                .background(white,RoundedCornerShape(topStart=36.dp,topEnd=36.dp))
                .navigationBarsPadding().padding(horizontal=26.dp,vertical=32.dp)) {
                if(otp) {
                    Label("+91 "+model.phone,21,plum,700)
                    TextButton(onClick=model::editNumber,enabled=phoneEnabled,contentPadding=PaddingValues(0.dp)) {
                        Label("Change number",15,berry,600)
                    }
                }
                Label(if(otp) "Verification code" else "Mobile number",15,berry,600)
                TextField(
                    value=if(otp) model.code else model.phone,
                    onValueChange={ value ->
                        if (otp) model.code = otpDigits(value)
                        else model.phone = mobileDigits(value)
                        model.error=""
                    },
                    enabled=phoneEnabled, singleLine=true,
                    modifier=Modifier.fillMaxWidth(),
                    prefix=if(otp) null else {{ Label("+91  ",18,plum,600) }},
                    placeholder={ Label(if(!otp) "10-digit number" else "6-digit code",17,secondary,400) },
                    trailingIcon={Icon(if(otp) Icons.Rounded.Lock else Icons.Rounded.Phone,null,tint=secondary)},
                    textStyle=TextStyle(fontFamily=sans,fontSize=19.sp,color=plum,letterSpacing=if(otp) 5.sp else 0.sp),
                    colors=TextFieldDefaults.colors(focusedContainerColor=white,unfocusedContainerColor=white,
                        disabledContainerColor=white,focusedIndicatorColor=berry,unfocusedIndicatorColor=Color(0xFFBBB4BF),cursorColor=berry),
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number,imeAction=ImeAction.Done),
                    keyboardActions=KeyboardActions(onDone={submit()})
                )
                Spacer(Modifier.height(12.dp))
                if(model.error.isNotBlank()) Label(model.error,14,berry,600)
                if (!testing && !model.configured) {
                    Label("Sign-in is unavailable. This build needs a Firebase configuration.",14,berry,600)
                } else if(!testing && !otp) {
                    Label("Google receives your number for verification and abuse prevention. SMS charges may apply.",13,secondary)
                }
                Spacer(Modifier.height(24.dp))
                Surface(onClick=submit,enabled=phoneEnabled,shape=CircleShape,color=Color.Transparent) {
                    Box(Modifier.fillMaxWidth().background(gradient).heightIn(min=56.dp),contentAlignment=Alignment.Center) {
                        if(model.busy && !model.googlePending) CircularProgressIndicator(Modifier.size(23.dp),color=white,strokeWidth=2.dp)
                        else if(testing) Label(if(otp) "Sign in" else "Continue",16,white,700)
                        else Label(if(otp) "Verify and sign in" else "Send verification code",16,white,700)
                    }
                }
                if(otp && !testing) {
                    TextButton(onClick={model.send(activity)},enabled=model.configured && !model.busy && seconds==0,modifier=Modifier.fillMaxWidth()) {
                        Label(if(seconds>0) "Resend in $seconds s" else "Resend code",15,berry,600)
                    }
                } else if(!otp) {
                    Row(Modifier.padding(vertical=24.dp),verticalAlignment=Alignment.CenterVertically) {
                        HorizontalDivider(Modifier.weight(1f),color=Color(0xFFE5DFE6))
                        Label("or",Modifier.padding(horizontal=16.dp),14,secondary,500)
                        HorizontalDivider(Modifier.weight(1f),color=Color(0xFFE5DFE6))
                    }
                    OutlinedButton(onClick={
                        focus.clearFocus()
                        model.google(activity)
                    },enabled=model.configured && !model.busy,modifier=Modifier.fillMaxWidth().heightIn(min=54.dp),
                        border=BorderStroke(1.dp,Color(0xFFC6C2CA))) {
                        Image(painterResource(R.drawable.google_g),null,Modifier.size(21.dp))
                        Spacer(Modifier.width(12.dp))
                        Label(if (model.googlePending) "Signing in…" else "Sign in with Google",16,plum,600)
                    }
                    if (model.offerAlternate && !model.busy) {
                        TextButton(onClick = { model.google(activity, alternate = true) },
                            modifier = Modifier.fillMaxWidth()) {
                            Label("Try another Google account picker",14,berry,600)
                        }
                    }
                }
            }
        }
    }
}
