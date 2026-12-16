package `in`.saarthi.driver

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun EmptyPanel(icon: ImageVector, title: String, body: String) {
    Column(Modifier.fillMaxWidth().background(panel,rounded).padding(22.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Icon(icon,null,Modifier.size(32.dp),tint=accent)
        Label(title,19,ink,700)
        Label(body,15,muted,400)
    }
}

@Composable
fun Preferences(account: String, rules: Rules, save: (Rules)->Unit, signOut: () -> Unit, connections: () -> Unit) {
    AccountOptions(account,connections)
    Label("Recommendation rules",19,ink,700)
    Label("Pickup and payout limits apply to Home. All Rides includes every detected ride alert.",14,muted)
    Column(Modifier.fillMaxWidth().background(panel,rounded).padding(12.dp)) {
        Stepper("Max pickup", "${rules.limit} km",rules.limit,1..10,1) {save(rules.copy(limit=it))}
        Stepper("Min payout","₹${rules.minimum}",rules.minimum,0..1000,50) {save(rules.copy(minimum=it))}
        Stepper("Cost per km","₹${rules.perKm}",rules.perKm,0..30,1) {save(rules.copy(perKm=it))}
    }
    Button(onClick=signOut,modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(0.dp),
        colors=ButtonDefaults.buttonColors(containerColor=Color.Transparent)) {
        Box(Modifier.fillMaxWidth().background(gradient).padding(15.dp),contentAlignment=Alignment.Center) {
            Label("Sign out",16,white,700)
        }
    }
}

@Composable
private fun Stepper(title:String,value:String,number:Int,range:IntRange,step:Int,update:(Int)->Unit) {
    Across {
        Label(title,Modifier.weight(1f),15,ink,500)
        IconButton(onClick={update(number-step)},enabled=number-step in range,
            colors=IconButtonDefaults.iconButtonColors(contentColor=ink,disabledContentColor=muted.copy(alpha=.4f))) {
            Icon(Icons.Rounded.Remove,"Decrease "+title)
        }
        Label(value,16,accent,700)
        IconButton(onClick={update(number+step)},enabled=number+step in range,
            colors=IconButtonDefaults.iconButtonColors(contentColor=ink,disabledContentColor=muted.copy(alpha=.4f))) {
            Icon(Icons.Rounded.Add,"Increase "+title)
        }
    }
}
