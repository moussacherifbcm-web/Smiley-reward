package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException

// Structures for our state-driven mockup
data class PartnerOffer(
    val id: Int,
    val name: String,
    val logoEmoji: String,
    val description: String,
    val installReward: Int,
    val lvl5Reward: Int,
    val lvl10Reward: Int,
    val lvl20Reward: Int,
    val installed: Boolean = false,
    val completedLvl5: Boolean = false,
    val completedLvl10: Boolean = false,
    val completedLvl20: Boolean = false
)

data class WithdrawalRequest(
    val id: String,
    val userName: String,
    val amountCoins: Int,
    val amountEuros: Double,
    val paymentMethod: String,
    val paymentNumber: String,
    val dateStr: String,
    val status: String, // "En attente", "En cours d'examen", "Validé", "Payé", "Rejeté"
    val note: String = ""
)

data class SmileyUser(
    val id: String,
    val name: String,
    val email: String,
    val profileEmoji: String,
    val coins: Int,
    val level: Int,
    var status: String = "Actif" // "Actif", "Suspendu", "Banni"
)

data class RewardItem(
    val id: String,
    var name: String,
    var description: String,
    val logoEmoji: String,
    var coinCost: Int,
    var valueEuros: Double
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MainAppContainer()
            }
        }
    }
}

@Composable
fun MainAppContainer() {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    // 1. Centralized Application States for real interaction
    var userCoins by rememberSaveable { mutableStateOf(11500) } // High starting so withdrawal features can be immediately tested!
    var userXP by rememberSaveable { mutableStateOf(750) }
    var userLevel by rememberSaveable { mutableStateOf(4) }
    var todayAdViews by rememberSaveable { mutableStateOf(2) }
    var totalAdRevenuePlatform by rememberSaveable { mutableStateOf(128.50) }
    var totalPartnerRevenuePlatform by rememberSaveable { mutableStateOf(412.00) }
    
    // Referral State
    val referralCode = "SMILEY-JO7"
    var referralGains by rememberSaveable { mutableStateOf(20) }
    var referralsList = remember { 
        mutableStateListOf(
            "Mamadou Diallo" to "5 Coins",
            "Awa Koné" to "5 Coins",
            "Moussa Diop" to "5 Coins",
            "Chantal Touré" to "5 Coins"
        )
    }

    // Daily rewards list (Day 1..7)
    val dailyRewardsAmounts = remember { mutableStateListOf(50, 75, 100, 120, 150, 200, 500) }
    var claimedDays by rememberSaveable { mutableStateOf(setOf(1, 2)) } // Days 1 & 2 pre-claimed

    // Partner apps list
    var partnerOffers = remember {
        mutableStateListOf(
            PartnerOffer(1, "TikTok Rewards", "📱", "Regardez des vidéos courtes et gagnez rapidement", 50, 100, 250, 500),
            PartnerOffer(2, "Cashzine", "📰", "Lisez les actualités quotidiennes rémunérées", 40, 80, 200, 400),
            PartnerOffer(3, "Yoho Gold", "🎮", "Atteignez le niveau 15 du jeu d'aventure fantastique", 100, 200, 400, 800)
        )
    }

    // Dynamic list of cash-out/redeem rewards
    val rewardItems = remember {
        mutableStateListOf(
            RewardItem("R-01", "Orange Money (Petite)", "Retrait d'argent Orange Money direct", "🍊", 5000, 5.0),
            RewardItem("R-02", "Orange Money (Standard)", "Retrait d'argent Orange Money direct", "🍊", 10000, 10.0),
            RewardItem("R-03", "Wave Money Pay", "Crédit instantané sur votre compte Wave mobile", "🌊", 10000, 10.0),
            RewardItem("R-04", "Moov Money Cash", "Crédit direct sur votre portefeuille Moov", "🐮", 5000, 5.0),
            RewardItem("R-05", "Carte Cadeau Google Play", "Code numérique envoyé sous 48h", "🎮", 15000, 15.0),
            RewardItem("R-06", "Bon d'achat Amazon", "Code promo Amazon de 10 €", "📦", 10000, 10.0)
        )
    }

    // Withdrawal list (shared user & admin dashboard)
    val withdrawals = remember {
        mutableStateListOf(
            WithdrawalRequest("W-7832", "Jean Dupont", 10000, 10.0, "Orange Money", "+225 07070707", "07/06/2026", "Validé", "Traitement initié"),
            WithdrawalRequest("W-4512", "Jean Dupont", 10000, 10.0, "Wave", "+221 771234567", "08/06/2026", "En attente")
        )
    }

    // Global Registered Users
    val registeredUsers = remember {
        mutableStateListOf(
            SmileyUser("U-01", "Jean Dupont", "jean.dupont@example.com", "😊", 11500, 4, "Actif"),
            SmileyUser("U-02", "Amina Sow", "amina@example.com", "🌟", 4200, 2, "Actif"),
            SmileyUser("U-03", "Koffi Yao", "koffi@example.com", "🦁", 8900, 3, "Actif"),
            SmileyUser("U-04", "Alice Smith", "alice@example.com", "🎮", 13000, 5, "Suspendu"),
            SmileyUser("U-05", "Cheick Keita", "cheick@example.com", "🎭", 200, 1, "Banni")
        )
    }

    // Dynamic Reward values configurable in Admin Panel
    var rewardPerAd by rememberSaveable { mutableStateOf(5) }
    var rewardPerReferral by rememberSaveable { mutableStateOf(5) }

    // Admin Mode toggle
    var isAdminMode by rememberSaveable { mutableStateOf(false) }
    var adminSecurityPin by rememberSaveable { mutableStateOf("1337") }
    var showAdminPinDialog by remember { mutableStateOf(false) }
    var enteredAdminPin by remember { mutableStateOf("") }
    var adminPinError by remember { mutableStateOf("") }

    // Google Ads Configuration
    var admobAppId by rememberSaveable { mutableStateOf("ca-app-pub-3940256099942544~3347511713") }
    var admobAdUnitId by rememberSaveable { mutableStateOf("ca-app-pub-3940256099942544/5224354917") }

    // Partner Applications & API Integration Configuration
    var partnerApiKey by rememberSaveable { mutableStateOf("smiley_sk_94a3b8_live_key") }
    var partnerPostbackUrl by rememberSaveable { mutableStateOf("https://api.smileyreward.com/v1/postback") }

    // Firebase Security & Connection Params
    var firebaseApiKey by rememberSaveable { mutableStateOf("") }
    var firebaseProjectId by rememberSaveable { mutableStateOf("") }
    var firebaseAppId by rememberSaveable { mutableStateOf("") }
    var isFirebaseRealtime by rememberSaveable { mutableStateOf(false) }

    // Session Management and User details
    var isUserLoggedIn by rememberSaveable { mutableStateOf(false) }
    var loggedInUserEmail by rememberSaveable { mutableStateOf("") }
    var loggedInUserName by rememberSaveable { mutableStateOf("") }
    var loggedInUserUid by rememberSaveable { mutableStateOf("") }
    var loggedInUserProfileEmoji by rememberSaveable { mutableStateOf("😊") }

    var firebaseInitStatus by remember { mutableStateOf("Mode Simulation Actif") }
    var isFirebaseSuccessfullyLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(firebaseApiKey, firebaseProjectId, firebaseAppId, isFirebaseRealtime) {
        if (isFirebaseRealtime && firebaseApiKey.isNotBlank() && firebaseProjectId.isNotBlank() && firebaseAppId.isNotBlank()) {
            try {
                val options = FirebaseOptions.Builder()
                    .setApiKey(firebaseApiKey)
                    .setProjectId(firebaseProjectId)
                    .setApplicationId(firebaseAppId)
                    .build()
                
                val currentApps = FirebaseApp.getApps(context)
                val app = if (currentApps.isEmpty()) {
                    FirebaseApp.initializeApp(context, options)
                } else {
                    currentApps[0]
                }
                
                val auth = FirebaseAuth.getInstance(app)
                isFirebaseSuccessfullyLoaded = true
                firebaseInitStatus = "Initialisé avec succès"
                val fbUser = auth.currentUser
                if (fbUser != null) {
                    isUserLoggedIn = true
                    loggedInUserEmail = fbUser.email ?: ""
                    loggedInUserName = fbUser.displayName ?: fbUser.email?.substringBefore("@") ?: "Utilisateur"
                    loggedInUserUid = fbUser.uid
                }
            } catch (e: Exception) {
                isFirebaseSuccessfullyLoaded = false
                firebaseInitStatus = "Erreur: ${e.localizedMessage ?: e.message}"
            }
        } else {
            isFirebaseSuccessfullyLoaded = false
            firebaseInitStatus = "Mode Simulation Actif"
        }
    }

    // Navigation Tab state
    var selectedTab by rememberSaveable { mutableStateOf(0) }

    // Interactive Dialog state
    var showAdSimulator by remember { mutableStateOf(false) }
    var adSimulationProgress by remember { mutableStateOf(0f) }
    var isAdCompleted by remember { mutableStateOf(false) }

    // Withdrawal Form dialog
    var showWithdrawalDialog by remember { mutableStateOf(false) }
    var selectedRewardItemIdx by remember { mutableStateOf(0) }
    var selectedPaymentMethod by remember { mutableStateOf("Orange Money") }
    var paymentPhoneNumber by remember { mutableStateOf("") }
    var withdrawalError by remember { mutableStateOf("") }

    // Global Push Notification Alert simulator overlay
    var activeGlobalNotification by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Navigation rail & canonical compact logic checker
    val isTablet = false // Default compact sizing

    fun onLoginUser(email: String, pass: String, onCompleted: (Boolean, String) -> Unit) {
        if (isFirebaseRealtime && isFirebaseSuccessfullyLoaded) {
            try {
                val app = FirebaseApp.getInstance()
                val auth = FirebaseAuth.getInstance(app)
                auth.signInWithEmailAndPassword(email, pass)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            val fbUser = auth.currentUser
                            if (fbUser != null) {
                                isUserLoggedIn = true
                                loggedInUserEmail = fbUser.email ?: ""
                                loggedInUserName = fbUser.displayName ?: fbUser.email?.substringBefore("@") ?: "Utilisateur"
                                loggedInUserUid = fbUser.uid
                                
                                val exists = registeredUsers.any { it.email.equals(email, ignoreCase = true) }
                                if (!exists) {
                                    registeredUsers.add(SmileyUser(fbUser.uid, loggedInUserName, email, loggedInUserProfileEmoji, 0, 1))
                                } else {
                                    val matched = registeredUsers.find { it.email.equals(email, ignoreCase = true) }
                                    if (matched != null) {
                                        userCoins = matched.coins
                                        userLevel = matched.level
                                    }
                                }
                                onCompleted(true, "Connexion Firebase réussie !")
                            } else {
                                onCompleted(false, "Session Firebase invalide.")
                            }
                        } else {
                            onCompleted(false, task.exception?.localizedMessage ?: "Identifiants invalides.")
                        }
                    }
            } catch (e: Exception) {
                onCompleted(false, "Crash Firebase: ${e.localizedMessage}")
            }
        } else {
            val foundUser = registeredUsers.find { it.email.equals(email, ignoreCase = true) }
            if (foundUser != null) {
                if (foundUser.status == "Suspendu" || foundUser.status == "Banni") {
                    onCompleted(false, "Ce compte est actuellement sous le statut: ${foundUser.status} !")
                } else {
                    isUserLoggedIn = true
                    loggedInUserEmail = foundUser.email
                    loggedInUserName = foundUser.name
                    loggedInUserUid = foundUser.id
                    loggedInUserProfileEmoji = foundUser.profileEmoji
                    userCoins = foundUser.coins
                    userLevel = foundUser.level
                    onCompleted(true, "Connexion Sandbox réussie (Compte Simulation) !")
                }
            } else {
                onCompleted(false, "L'utilisateur ($email) n'existe pas. Veuillez vous inscrire d'abord !")
            }
        }
    }

    fun onRegisterUser(name: String, email: String, pass: String, onCompleted: (Boolean, String) -> Unit) {
        if (isFirebaseRealtime && isFirebaseSuccessfullyLoaded) {
            try {
                val app = FirebaseApp.getInstance()
                val auth = FirebaseAuth.getInstance(app)
                auth.createUserWithEmailAndPassword(email, pass)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            val fbUser = auth.currentUser
                            val userProfileChange = com.google.firebase.auth.userProfileChangeRequest {
                                displayName = name
                            }
                            fbUser?.updateProfile(userProfileChange)?.addOnCompleteListener {
                                isUserLoggedIn = true
                                loggedInUserEmail = email
                                loggedInUserName = name
                                loggedInUserUid = fbUser.uid
                                
                                val alreadyExists = registeredUsers.any { it.email.equals(email, ignoreCase = true) }
                                if (!alreadyExists) {
                                    registeredUsers.add(SmileyUser(fbUser.uid, name, email, loggedInUserProfileEmoji, 11500, 4))
                                }
                                onCompleted(true, "Compte Firebase créé avec succès !")
                            }
                        } else {
                            onCompleted(false, task.exception?.localizedMessage ?: "Erreur de création.")
                        }
                    }
            } catch (e: Exception) {
                onCompleted(false, "Crash Firebase: ${e.localizedMessage}")
            }
        } else {
            val exists = registeredUsers.any { it.email.equals(email, ignoreCase = true) }
            if (exists) {
                onCompleted(false, "Erreur: Cette adresse email est déjà enregistrée.")
            } else {
                val newUid = "U-${(100..999).random()}"
                val newUser = SmileyUser(newUid, name, email, "😊", 11500, 4)
                registeredUsers.add(0, newUser)
                
                isUserLoggedIn = true
                loggedInUserEmail = email
                loggedInUserName = name
                loggedInUserUid = newUid
                loggedInUserProfileEmoji = "😊"
                userCoins = 11500
                userLevel = 4
                onCompleted(true, "Inscription Sandbox effectuée avec succès !")
            }
        }
    }

    fun onLogoutUser() {
        if (isFirebaseRealtime && isFirebaseSuccessfullyLoaded) {
            try {
                val app = FirebaseApp.getInstance()
                FirebaseAuth.getInstance(app).signOut()
            } catch (e: Exception) {}
        }
        isUserLoggedIn = false
        loggedInUserEmail = ""
        loggedInUserName = ""
        loggedInUserUid = ""
        selectedTab = 0
        Toast.makeText(context, "Session déconnectée avec succès !", Toast.LENGTH_SHORT).show()
    }

    // Method to send simulated broadcast notification
    fun triggerPushNotification(title: String, message: String) {
        coroutineScope.launch {
            activeGlobalNotification = Pair(title, message)
            delay(4000)
            activeGlobalNotification = null
        }
    }

    // Interactive ad runner
    fun startAdSimulation() {
        if (todayAdViews >= 10) {
            Toast.makeText(context, "Limite quotidienne de 10 publicités atteinte !", Toast.LENGTH_LONG).show()
            return
        }
        showAdSimulator = true
        adSimulationProgress = 0f
        isAdCompleted = false
        
        coroutineScope.launch {
            for (i in 1..10) {
                delay(300)
                adSimulationProgress = i / 10f
            }
            isAdCompleted = true
            todayAdViews += 1
            userCoins += rewardPerAd
            userXP += 15
            if (userXP >= 1000) {
                userXP = 0
                userLevel += 1
            }
            totalAdRevenuePlatform += 0.25 // Admin revenue estimation increment
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!isUserLoggedIn) {
            LoginScreen(
                isFirebaseRealtime = isFirebaseRealtime,
                isFirebaseLoaded = isFirebaseSuccessfullyLoaded,
                firebaseStatusText = firebaseInitStatus,
                onLogin = ::onLoginUser,
                onRegister = ::onRegisterUser,
                onConfigureSimulationKey = { apiKey, projId, appId, activate ->
                    firebaseApiKey = apiKey
                    firebaseProjectId = projId
                    firebaseAppId = appId
                    isFirebaseRealtime = activate
                },
                registeredUsers = registeredUsers
            )
        } else if (!isAdminMode) {
            // --- USER DASHBOARD ---
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Default.Home, contentDescription = "Accueil") },
                            label = { Text(stringResource(R.string.nav_home), style = MaterialTheme.typography.labelSmall) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = { Icon(Icons.Default.List, contentDescription = "Offres") },
                            label = { Text("Missions/Offres", style = MaterialTheme.typography.labelSmall) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = { Icon(Icons.Default.Star, contentDescription = "Classement") },
                            label = { Text(stringResource(R.string.nav_leaderboard), style = MaterialTheme.typography.labelSmall) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            icon = { Icon(Icons.Default.Person, contentDescription = "Profil") },
                            label = { Text(stringResource(R.string.nav_profile), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            ) { paddingValues ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    // Header App Brand Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showAdminPinDialog = true
                                    enteredAdminPin = ""
                                    adminPinError = ""
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.smiley_icon_1780913978881),
                                contentDescription = "Smiley Logo",
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            )
                            Text(
                                "SmileyReward",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = (-0.5).sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        // Hot switch notification indicator
                        IconButton(onClick = { 
                            triggerPushNotification("Félicitations 🎉", "Vous avez reçu un bonus partenaire de 50 Coins !") 
                            userCoins += 50
                        }) {
                            BadgedBox(badge = { Badge { Text("1") } }) {
                                Icon(Icons.Default.Notifications, contentDescription = "Alerts")
                            }
                        }
                    }

                    // Sliding Content views based on tab choice
                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            0 -> HomeScreen(
                                userCoins = userCoins,
                                userXP = userXP,
                                userLevel = userLevel,
                                todayAdViews = todayAdViews,
                                claimedDays = claimedDays,
                                dailyRewardsAmounts = dailyRewardsAmounts,
                                onClaimDaily = { day, amount ->
                                    claimedDays = claimedDays + day
                                    userCoins += amount
                                    userXP += 50
                                    if (userXP >= 1000) { userXP = 0; userLevel += 1 }
                                    Toast.makeText(context, "Check-in Jour $day : +$amount pièces !", Toast.LENGTH_SHORT).show()
                                },
                                onWatchAdRequest = { startAdSimulation() },
                                onConfigureWithdrawal = { showWithdrawalDialog = true }
                            )
                            1 -> OffersAndMissionsScreen(
                                todayAdViews = todayAdViews,
                                partnerOffers = partnerOffers,
                                onWatchAdRequest = { startAdSimulation() },
                                onInteractOffer = { offerId, actionType ->
                                    val idx = partnerOffers.indexOfFirst { it.id == offerId }
                                    if (idx != -1) {
                                        val off = partnerOffers[idx]
                                        when (actionType) {
                                            "install" -> {
                                                partnerOffers[idx] = off.copy(installed = true)
                                                userCoins += off.installReward
                                                totalPartnerRevenuePlatform += 0.80
                                                Toast.makeText(context, "Installation réussie de ${off.name} : +${off.installReward} pièces !", Toast.LENGTH_LONG).show()
                                            }
                                            "lvl5" -> {
                                                partnerOffers[idx] = off.copy(completedLvl5 = true)
                                                userCoins += off.lvl5Reward
                                                totalPartnerRevenuePlatform += 1.25
                                                Toast.makeText(context, "Objectif Niveau 5 atteint : +${off.lvl5Reward} pièces !", Toast.LENGTH_LONG).show()
                                            }
                                            "lvl10" -> {
                                                partnerOffers[idx] = off.copy(completedLvl10 = true)
                                                userCoins += off.lvl10Reward
                                                totalPartnerRevenuePlatform += 2.10
                                                Toast.makeText(context, "Objectif Niveau 10 atteint : +${off.lvl10Reward} pièces !", Toast.LENGTH_LONG).show()
                                            }
                                            "lvl20" -> {
                                                partnerOffers[idx] = off.copy(completedLvl20 = true)
                                                userCoins += off.lvl20Reward
                                                totalPartnerRevenuePlatform += 4.50
                                                Toast.makeText(context, "Objectif Niveau 20 atteint : +${off.lvl20Reward} pièces !", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                        userXP += 100
                                        if (userXP >= 1000) { userXP = 0; userLevel += 1 }
                                    }
                                }
                            )
                            2 -> LeaderboardScreen(userCoins = userCoins, userName = loggedInUserName, userLevel = userLevel)
                            3 -> ProfileScreen(
                                userCoins = userCoins,
                                userLevel = userLevel,
                                userName = loggedInUserName,
                                userEmail = loggedInUserEmail,
                                userProfileEmoji = loggedInUserProfileEmoji,
                                referralCode = referralCode,
                                referralGains = referralGains,
                                referralsList = referralsList,
                                withdrawals = withdrawals,
                                onOpenWithdrawal = { showWithdrawalDialog = true },
                                onSimulateInvite = {
                                    val names = listOf("Ismael Diallo", "Fatou Sylla", "David Gomez", "Sarah Meité")
                                    val buddy = names.random()
                                    referralsList.add(0, buddy to "+$rewardPerReferral Coins")
                                    referralGains += rewardPerReferral
                                    userCoins += rewardPerReferral
                                    Toast.makeText(context, "$buddy a rejoint avec votre code ! +$rewardPerReferral Coins gagnés !", Toast.LENGTH_LONG).show()
                                },
                                onLogout = { onLogoutUser() }
                            )
                        }
                    }
                }
            }
        } else {
            // --- HIDE CENTRAL ADMIN DASHBOARD ---
            AdminCabinetScreen(
                withdrawals = withdrawals,
                registeredUsers = registeredUsers,
                totalAdRevenue = totalAdRevenuePlatform,
                totalPartnerRevenue = totalPartnerRevenuePlatform,
                rewardPerAd = rewardPerAd,
                rewardPerReferral = rewardPerReferral,
                dailyRewardsAmounts = dailyRewardsAmounts,
                onUpdateAdReward = { rewardPerAd = it },
                onUpdateReferralReward = { rewardPerReferral = it },
                onExitAdmin = { isAdminMode = false },
                onUpdateWithdrawalStatus = { id, newStatus ->
                    val idx = withdrawals.indexOfFirst { it.id == id }
                    if (idx != -1) {
                        val original = withdrawals[idx]
                        withdrawals[idx] = original.copy(status = newStatus)
                        Toast.makeText(context, "Retrait $id mis à jour: $newStatus", Toast.LENGTH_SHORT).show()
                    }
                },
                onTriggerGlobalNotification = { title, msg ->
                    triggerPushNotification(title, msg)
                },
                adminSecurityPin = adminSecurityPin,
                onUpdateAdminPin = { adminSecurityPin = it },
                admobAppId = admobAppId,
                onUpdateAdmobAppId = { admobAppId = it },
                admobAdUnitId = admobAdUnitId,
                onUpdateAdmobAdUnitId = { admobAdUnitId = it },
                partnerApiKey = partnerApiKey,
                onUpdatePartnerApiKey = { partnerApiKey = it },
                partnerPostbackUrl = partnerPostbackUrl,
                onUpdatePartnerPostbackUrl = { partnerPostbackUrl = it },
                firebaseApiKey = firebaseApiKey,
                onUpdateFirebaseApiKey = { firebaseApiKey = it },
                firebaseProjectId = firebaseProjectId,
                onUpdateFirebaseProjectId = { firebaseProjectId = it },
                firebaseAppId = firebaseAppId,
                onUpdateFirebaseAppId = { firebaseAppId = it },
                isFirebaseRealtime = isFirebaseRealtime,
                onUpdateIsFirebaseRealtime = { isFirebaseRealtime = it },
                firebaseInitStatus = firebaseInitStatus,
                rewardItems = rewardItems,
                onUpdateRewardItem = { id, newName, newCost, newValue ->
                    val idx = rewardItems.indexOfFirst { it.id == id }
                    if (idx != -1) {
                        rewardItems[idx] = rewardItems[idx].copy(name = newName, coinCost = newCost, valueEuros = newValue)
                    }
                }
            )
        }

        // --- GLOBAL PUSH NOTIFICATION SIMULATOR CARD ---
        AnimatedVisibility(
            visible = activeGlobalNotification != null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 40.dp)
                .padding(horizontal = 24.dp)
        ) {
            activeGlobalNotification?.let { (title, msg) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🔔", fontSize = 18.sp)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(msg, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // --- AD SIMULATOR DIALOG OVERLAY ---
        if (showAdSimulator) {
            Dialog(onDismissRequest = { /* Force watch to end */ }) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1C1A)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("AdMob Rewarded Video", color = Color.White, style = MaterialTheme.typography.labelSmall)
                            Text("Émission ${todayAdViews + 1}/10", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                        }
                        
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .background(Color.Black, RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("🎥", fontSize = 48.sp)
                                if (!isAdCompleted) {
                                    Text("Vidéo sponsorisée en cours de lecture...", color = Color.LightGray, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                                } else {
                                    Text("Vidéo terminée avec succès !", color = Color.Green, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                }
                            }
                        }

                        LinearProgressIndicator(
                            progress = adSimulationProgress,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.DarkGray
                        )

                        if (isAdCompleted) {
                            Button(
                                onClick = { showAdSimulator = false },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text("Fermer et recevoir $rewardPerAd Coins 🟡", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text("N'appuyez pas sur retour. Récompense dans quelques secondes...", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        }
                    }
                }
            }
        }

        // --- SECURE ADMIN PIN DIALOG OVERLAY ---
        if (showAdminPinDialog) {
            Dialog(onDismissRequest = { showAdminPinDialog = false }) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Sécurisé",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            "Accès Admin Sécurisé",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                            "Cette zone est strictement réservée à l'administrateur de SmileyReward. Veuillez renseigner le code PIN de sécurité secret (SmileyShield) pour vérifier votre identité.",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = enteredAdminPin,
                            onValueChange = { 
                                enteredAdminPin = it 
                                adminPinError = ""
                            },
                            label = { Text("Code PIN de sécurité") },
                            placeholder = { Text("Ex: 1337") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = adminPinError.isNotEmpty(),
                            supportingText = {
                                if (adminPinError.isNotEmpty()) {
                                    Text(adminPinError, color = MaterialTheme.colorScheme.error)
                                } else {
                                    Text("PIN d'usine actuel : $adminSecurityPin (modifiable en admin)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showAdminPinDialog = false },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Annuler")
                            }

                            Button(
                                onClick = {
                                    if (enteredAdminPin == adminSecurityPin) {
                                        isAdminMode = true
                                        showAdminPinDialog = false
                                        Toast.makeText(context, "🔓 Accès accordé ! Bienvenue dans le Cabinet.", Toast.LENGTH_LONG).show()
                                    } else {
                                        adminPinError = "❌ Code PIN incorrect"
                                    }
                                },
                                modifier = Modifier.weight(1.1f),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Confirmer", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- WITHDRAWAL FORM DIALOG OVERLAY ---
        if (showWithdrawalDialog) {
            Dialog(onDismissRequest = { showWithdrawalDialog = false }) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Faire une demande de retrait", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { showWithdrawalDialog = false }) {
                                Icon(Icons.Default.Clear, contentDescription = "Fermer")
                            }
                        }

                        Divider()

                        // Convert details
                        Text("Chaque récompense est traitée et validée par l'administrateur sous un délai de 24 à 72 heures ouvrables.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        
                        Text("Votre Solde actuel: $userCoins Coins (≈ ${userCoins / 1000.0} €)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                        Text("Sélectionnez votre cadeau ou mode de retrait :", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        
                        // Scrollable list of configured rewards
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            rewardItems.forEachIndexed { index, reward ->
                                val isSelected = selectedRewardItemIdx == index
                                val isAffordable = userCoins >= reward.coinCost
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { 
                                            selectedRewardItemIdx = index
                                            selectedPaymentMethod = reward.name
                                            withdrawalError = ""
                                        },
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                    ),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(reward.logoEmoji, fontSize = 24.sp)
                                            Column {
                                                Text(reward.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                                Text(reward.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("${reward.coinCost} Coins", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Black, color = if (isAffordable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                                            Text(String.format("%.2f €", reward.valueEuros), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.Gray)
                                        }
                                    }
                                }
                            }
                        }

                        val activeReward = rewardItems.getOrElse(selectedRewardItemIdx) { rewardItems[0] }
                        val isEmailDelivery = activeReward.name.contains("Play", ignoreCase = true) || activeReward.name.contains("Amazon", ignoreCase = true)

                        OutlinedTextField(
                            value = paymentPhoneNumber,
                            onValueChange = { paymentPhoneNumber = it },
                            label = { Text(if (isEmailDelivery) "Adresse E-mail de livraison" else "Numéro de téléphone de paiement (ex: +225...)") },
                            leadingIcon = { Icon(if (isEmailDelivery) Icons.Default.Email else Icons.Default.Phone, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (withdrawalError.isNotEmpty()) {
                            Text(withdrawalError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                        }

                        // Instructions
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text(
                                    stringResource(R.string.withdrawal_processing_note),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (userCoins < activeReward.coinCost) {
                                    withdrawalError = "Solde insuffisant ! Vous devez avoir au moins ${activeReward.coinCost} Coins pour obtenir ${activeReward.name}."
                                } else if (paymentPhoneNumber.trim().isEmpty()) {
                                    withdrawalError = if (isEmailDelivery) "Veuillez entrer votre adresse e-mail." else "Veuillez entrer votre numéro de paiement."
                                } else {
                                    withdrawalError = ""
                                    val coinsToWithdraw = activeReward.coinCost
                                    val valInEuros = activeReward.valueEuros
                                    userCoins -= coinsToWithdraw
                                    
                                    val newW = WithdrawalRequest(
                                        id = "W-${(1000..9999).random()}",
                                        userName = loggedInUserName,
                                        amountCoins = coinsToWithdraw,
                                        amountEuros = valInEuros,
                                        paymentMethod = activeReward.name,
                                        paymentNumber = paymentPhoneNumber,
                                        dateStr = "08/06/2026",
                                        status = "En attente"
                                    )
                                    withdrawals.add(0, newW)
                                    showWithdrawalDialog = false
                                    paymentPhoneNumber = ""
                                    Toast.makeText(context, "Demande de récompense ${activeReward.name} soumise avec succès !", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Text("Réclamer ${activeReward.name} (${activeReward.coinCost} pièces)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// SCREEN 1: DYNAMIC HOME
// ==========================================
@Composable
fun HomeScreen(
    userCoins: Int,
    userXP: Int,
    userLevel: Int,
    todayAdViews: Int,
    claimedDays: Set<Int>,
    dailyRewardsAmounts: List<Int>,
    onClaimDaily: (Int, Int) -> Unit,
    onWatchAdRequest: () -> Unit,
    onConfigureWithdrawal: () -> Unit
) {
    val animatedXpProgress by animateFloatAsState(
        targetValue = userXP / 1000f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "xp_progress_anim"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        
        // 1. Balance & XP Premium Card (High Density visual guidelines matching yellow/orange gradient)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFFFBBF24), Color(0xFFF97316))
                    )
                )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            stringResource(R.string.balance_label),
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        AnimatedPointsDisplay(userCoins = userCoins)
                        Text(
                            "≈ ${String.format("%.2f", userCoins / 1000.0)} €",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onConfigureWithdrawal,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFFEA580C)
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                    ) {
                        Text(stringResource(R.string.withdraw_action), fontWeight = FontWeight.Bold)
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Experience/XP progress bar
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "XP: $userXP / 1000",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            "Niveau $userLevel PRO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedXpProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.2f)
                    )
                }
            }
        }

        // 2. Daily Rewards (7-Days Grid)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.daily_checkin),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Activité Streak J3",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                // Days row slider
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (day in 1..7) {
                        val isClaimed = claimedDays.contains(day)
                        val isToday = day == 3 // Simulated day 3 is active today
                        val rewardVal = dailyRewardsAmounts[day - 1]
                        
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    when {
                                        isClaimed -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                        isToday -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    }
                                )
                                .border(
                                    width = if (isToday) 2.dp else 1.dp,
                                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable(enabled = isToday && !isClaimed) {
                                    onClaimDaily(day, rewardVal)
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "Jour $day",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    if (day == 7) "🎁" else "🟡",
                                    fontSize = 18.sp
                                )
                                Text(
                                    "+$rewardVal",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                if (isClaimed) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Claimed",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                } else if (isToday) {
                                    Text(
                                        "RECLAMER",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Main Ad Videos Rewarded Quick Section
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Émissions publicitaires", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Regardez des vidéos pour gagner des pièces", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "$todayAdViews / 10 par jour",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Divider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color(0xFFFEF3C7), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🎬", fontSize = 24.sp)
                        }
                        Column {
                            Text("AdMob Video Rewarded", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text("+5 pièces par vidéo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Button(
                        onClick = onWatchAdRequest,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        enabled = todayAdViews < 10
                    ) {
                        Text(if (todayAdViews < 10) "Lancer" else "Limite acquise", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. Partner offers peek teaser
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Applications de Confiance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Voir toutes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { })
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🔥", fontSize = 28.sp)
                Column {
                    Text("Offres de Niveau Supérieur", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Complétez des tâches d'installation d'applis partenaires de confiance et progressez en XP !", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

// ==========================================
// SCREEN 2: DEFI & OFFRES PARTENAIRES PART
// ==========================================
@Composable
fun OffersAndMissionsScreen(
    todayAdViews: Int,
    partnerOffers: List<PartnerOffer>,
    onWatchAdRequest: () -> Unit,
    onInteractOffer: (Int, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Défis & Offres Partenaires", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
        Text("Sélectionnez et complétez les offres sponsorisées pour accumuler des pièces Smiley.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Rapid Ad Mission
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("⚡", fontSize = 24.sp)
                            Column {
                                Text("Défi Quotidien Émissions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Objectif : Regarder 5 publicités aujourd'hui", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LinearProgressIndicator(
                                progress = todayAdViews / 5f,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text("$todayAdViews / 5", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                        }

                        Button(
                            onClick = onWatchAdRequest,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            enabled = todayAdViews < 10
                        ) {
                            Text("Lancer l'émission", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Partner Offers Header
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text("Catalogue des Applications Partenaires", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            // Partner applications list
            items(partnerOffers) { offer ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(MaterialTheme.colorScheme.background, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(offer.logoEmoji, fontSize = 22.sp)
                                }
                                Column {
                                    Text(offer.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Black)
                                    Text(offer.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (!offer.installed) {
                                Button(
                                    onClick = { onInteractOffer(offer.id, "install") },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Installer (${offer.installReward} 🟡)", style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFFD1FAE5), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Installée ✓", color = Color(0xFF065F46), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (offer.installed) {
                            Divider(color = MaterialTheme.colorScheme.outlineVariant)
                            
                            Text("Faire les objectifs de niveau du partenaire :", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(if (offer.completedLvl5) Icons.Default.CheckCircle else Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (offer.completedLvl5) Color(0xFF10B981) else Color.Gray)
                                        Text("Atteindre le Niveau 5 (+${offer.lvl5Reward} Coins)", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (!offer.completedLvl5) {
                                        TextButton(onClick = { onInteractOffer(offer.id, "lvl5") }) {
                                            Text("Simuler réussite", style = MaterialTheme.typography.labelSmall)
                                        }
                                    } else {
                                        Text("Terminé", color = Color(0xFF10B981), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(if (offer.completedLvl10) Icons.Default.CheckCircle else Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (offer.completedLvl10) Color(0xFF10B981) else Color.Gray)
                                        Text("Atteindre le Niveau 10 (+${offer.lvl10Reward} Coins)", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (!offer.completedLvl10) {
                                        TextButton(onClick = { onInteractOffer(offer.id, "lvl10") }, enabled = offer.completedLvl5) {
                                            Text("Simuler réussite", style = MaterialTheme.typography.labelSmall)
                                        }
                                    } else {
                                        Text("Terminé", color = Color(0xFF10B981), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(if (offer.completedLvl20) Icons.Default.CheckCircle else Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (offer.completedLvl20) Color(0xFF10B981) else Color.Gray)
                                        Text("Atteindre le Niveau 20 (+${offer.lvl20Reward} Coins)", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (!offer.completedLvl20) {
                                        TextButton(onClick = { onInteractOffer(offer.id, "lvl20") }, enabled = offer.completedLvl10) {
                                            Text("Simuler réussite", style = MaterialTheme.typography.labelSmall)
                                        }
                                    } else {
                                        Text("Terminé", color = Color(0xFF10B981), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// SCREEN 3: LEADERBOARD / CLASSEMENT
// ==========================================
@Composable
fun LeaderboardScreen(userCoins: Int, userName: String, userLevel: Int) {
    val rankingList = listOf(
        Triple("🥇 Aminata Baldé", "154,200", "Niv 9"),
        Triple("🥈 Chérif Sylla", "141,800", "Niv 8"),
        Triple("🥉 Moussa Barry", "112,000", "Niv 7"),
        Triple("4. Ousmane Sow", "98,400", "Niv 7"),
        Triple("5. Fatou Ndiaye", "85,600", "Niv 6"),
        Triple("6. $userName (Vous)", "${String.format("%,d", userCoins)}", "Niv $userLevel PRO"),
        Triple("7. Alice Johnson", "10,200", "Niv 2"),
        Triple("8. David Touré", "9,800", "Niv 2"),
        Triple("9. Salimata Cissé", "8,200", "Niv 2"),
        Triple("10. Koffi Yao", "6,100", "Niv 1")
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Classement Général",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    "Découvrez le classement de la communauté des utilisateurs SmileyReward pour gagner du prestige !",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Podium section for the Top 3 players
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                // Silver: 2nd
                val second = rankingList[1]
                PodiumColumn(
                    name = second.first.replace("🥈 ", ""),
                    coins = second.second,
                    place = "2",
                    height = 80.dp,
                    color = Color(0xFF94A3B8),
                    emoji = "🥈",
                    modifier = Modifier.weight(1f)
                )

                // Gold: 1st
                val first = rankingList[0]
                PodiumColumn(
                    name = first.first.replace("🥇 ", ""),
                    coins = first.second,
                    place = "1",
                    height = 110.dp,
                    color = Color(0xFFFBBF24),
                    emoji = "🥇",
                    modifier = Modifier.weight(1.1f)
                )

                // Bronze: 3rd
                val third = rankingList[2]
                PodiumColumn(
                    name = third.first.replace("🥉 ", ""),
                    coins = third.second,
                    place = "3",
                    height = 65.dp,
                    color = Color(0xFFD97706),
                    emoji = "🥉",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Title for rest of ranking list
        item {
            Text(
                "Autres Membres Actifs",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        val remainingList = rankingList.drop(3)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    remainingList.forEachIndexed { index, (name, score, niv) ->
                        val isYou = name.contains("Vous")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isYou) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    name,
                                    style = if (isYou) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium
                                )
                                Box(
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(niv, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                                }
                            }
                            Text(
                                "$score 🟡",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (index < remainingList.size - 1) {
                            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PodiumColumn(
    name: String,
    coins: String,
    place: String,
    height: Dp,
    color: Color,
    emoji: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(color.copy(alpha = 0.15f), CircleShape)
                    .border(2.dp, color, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, fontSize = 28.sp)
            }
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .background(color, CircleShape)
                    .border(1.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(place, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
        Text(
            text = "$coins 🟡",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Black,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = 0.8f), color.copy(alpha = 0.3f))
                    ),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "#$place",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

// ==========================================
// SCREEN 4: USER PROFILE & WITHDRAWAL GATE
// ==========================================
@Composable
fun ProfileScreen(
    userCoins: Int,
    userLevel: Int,
    userName: String,
    userEmail: String,
    userProfileEmoji: String,
    referralCode: String,
    referralGains: Int,
    referralsList: List<Pair<String, String>>,
    withdrawals: List<WithdrawalRequest>,
    onOpenWithdrawal: () -> Unit,
    onSimulateInvite: () -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        
        // Profile Info Row Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(userProfileEmoji, fontSize = 36.sp)
                        }
                    }
                    
                    Column(modifier = Modifier.weight(1f)) {
                        Text(userName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Statut du compte : Actif", style = MaterialTheme.typography.bodySmall, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onLogout,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ExitToApp, contentDescription = "Exit", modifier = Modifier.size(16.dp))
                        Text("Déconnexion du compte", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Referral System Container
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Système de Parrainage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Partagez votre code unique de parrainage. Gagnez 5 pièces Smiley pour chaque ami inscrit !", style = MaterialTheme.typography.bodySmall)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Code : $referralCode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Black)
                    Button(
                        onClick = onSimulateInvite,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Simuler Invitation", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gains parrainage: $referralGains Coins 🟡", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("Filleuls: ${referralsList.size} invités", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }

                Divider()

                Text("Filleuls récents :", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (referralsList.isEmpty()) {
                        Text("Aucun filleul actif.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    } else {
                        referralsList.take(3).forEach { (name, gain) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("• $name", style = MaterialTheme.typography.bodySmall)
                                Text(gain, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Withdrawals & Transaction History list
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Historique de Retraits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Button(onClick = onOpenWithdrawal, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)) {
                        Text("Nouveau Retrait", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Text("Seuil minimal: 10 000 pièces. Taux: 1 000 Coins = 1 €.", style = MaterialTheme.typography.labelSmall)

                Divider()

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    withdrawals.forEach { req ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${req.paymentMethod} • ${req.paymentNumber}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                Text("${req.dateStr} • ${req.amountCoins} pièces", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                            
                            val statusBg = when (req.status) {
                                "Validé", "Payé" -> Color(0xFFD1FAE5)
                                "En cours d'examen" -> Color(0xFFFEF3C7)
                                "Rejeté" -> Color(0xFFFEE2E2)
                                else -> Color(0xFFE5E7EB) // "En attente"
                            }
                            val statusTc = when (req.status) {
                                "Validé", "Payé" -> Color(0xFF065F46)
                                "En cours d'examen" -> Color(0xFF92400E)
                                "Rejeté" -> Color(0xFF991B1B)
                                else -> Color(0xFF374151)
                            }
                            Box(
                                modifier = Modifier
                                    .background(statusBg, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(req.status, color = statusTc, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // CONSEIL & SÉCURITÉ DE COMPTE
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🛡️", fontSize = 20.sp)
                    Text("Sécurité & Guide Smiley", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                }
                Text(
                    "Votre compte est automatiquement protégé par notre système SmileyShield. Pour parrainer vos amis, partagez votre code unique et gagnez de nombreuses pièces bonuses par validation !",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ==========================================
// CENTRAL COCHED ADMIN SCREEN CABINET
// ==========================================
@Composable
fun AdminCabinetScreen(
    withdrawals: List<WithdrawalRequest>,
    registeredUsers: List<SmileyUser>,
    totalAdRevenue: Double,
    totalPartnerRevenue: Double,
    rewardPerAd: Int,
    rewardPerReferral: Int,
    dailyRewardsAmounts: List<Int>,
    onUpdateAdReward: (Int) -> Unit,
    onUpdateReferralReward: (Int) -> Unit,
    onExitAdmin: () -> Unit,
    onUpdateWithdrawalStatus: (String, String) -> Unit,
    onTriggerGlobalNotification: (String, String) -> Unit,
    adminSecurityPin: String,
    onUpdateAdminPin: (String) -> Unit,
    admobAppId: String,
    onUpdateAdmobAppId: (String) -> Unit,
    admobAdUnitId: String,
    onUpdateAdmobAdUnitId: (String) -> Unit,
    partnerApiKey: String,
    onUpdatePartnerApiKey: (String) -> Unit,
    partnerPostbackUrl: String,
    onUpdatePartnerPostbackUrl: (String) -> Unit,
    firebaseApiKey: String,
    onUpdateFirebaseApiKey: (String) -> Unit,
    firebaseProjectId: String,
    onUpdateFirebaseProjectId: (String) -> Unit,
    firebaseAppId: String,
    onUpdateFirebaseAppId: (String) -> Unit,
    isFirebaseRealtime: Boolean,
    onUpdateIsFirebaseRealtime: (Boolean) -> Unit,
    firebaseInitStatus: String,
    rewardItems: List<RewardItem>,
    onUpdateRewardItem: (String, String, Int, Double) -> Unit
) {
    val context = LocalContext.current
    var adminActiveTab by remember { mutableStateOf(0) }
    var notificationTitle by remember { mutableStateOf("") }
    var notificationMessage by remember { mutableStateOf("") }
    var userSearchText by remember { mutableStateOf("") }
    
    // Calculate values
    val totalCoinsDistributed = registeredUsers.sumOf { it.coins } + withdrawals.sumOf { it.amountCoins }
    val totalWithdrawalsValue = withdrawals.sumOf { it.amountEuros }
    val totalPaidValue = withdrawals.filter { it.status == "Payé" || it.status == "Validé" }.sumOf { it.amountEuros }
    val platformNetProfit = (totalAdRevenue + totalPartnerRevenue) - totalPaidValue

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A)) // Sleek Dark Slate background suited for an admin panel
            .statusBarsPadding()
    ) {
        
        // Header Admin Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🛠️", fontSize = 24.sp)
                Column {
                    Text("ADMIN CABINET", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                    Text("SmileyReward Back Office", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            }

            Button(
                onClick = onExitAdmin,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Retour Utilisateur", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        // Scrollable Tab navigation inside Admin panel
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf("Tableau de bord / Analytics", "Demandes Retraits", "Utilisateurs", "Config Récompenses", "APIs & Publicités", "Notifications Push")
            tabs.forEachIndexed { index, title ->
                FilterChip(
                    selected = adminActiveTab == index,
                    onClick = { adminActiveTab = index },
                    label = { Text(title, color = if (adminActiveTab == index) Color.Black else Color.LightGray) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFFBBF24),
                        containerColor = Color.Transparent
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Content Area depending on panel tab
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            when (adminActiveTab) {
                0 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Statistiques Générales & Analytics", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    
                    // Analytics Grid
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Utilisateurs Totaux", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                    Text("${registeredUsers.size}", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Utilisateurs Actifs", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                    Text("${registeredUsers.count { it.status == "Actif" }}", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Pièces Distribuées", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                    Text(String.format("%,d", totalCoinsDistributed), color = Color(0xFFF59E0B), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Retraits Totaux", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                    Text("${withdrawals.size} (${totalWithdrawalsValue} €)", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Rémunération Payée", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                    Text("${totalPaidValue} €", color = Color(0xFF10B981), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Bénéfices d'Application", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                    Text("${String.format("%.2f", platformNetProfit)} €", color = Color(0xFF3B82F6), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }

                    // Platform Sources details
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Sources de Revenu d'Application", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Revenus Publicités Google AdMob", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                                Text("${String.format("%.2f", totalAdRevenue)} €", color = Color.White, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Revenus Sponsorings / Applications Partenaires", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                                Text("${String.format("%.2f", totalPartnerRevenue)} €", color = Color.White, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                1 -> Column(modifier = Modifier.fillMaxSize()) {
                    Text("Examen et Validation Manuelle des Retraits", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                        items(withdrawals) { req ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text(req.userName, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text("Date: ${req.dateStr} • ID: ${req.id}", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(req.status, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Divider(color = Color.Gray.copy(alpha = 0.2f))

                                    Text("Détails: Retrai de ${req.amountCoins} pièces (valeur ${req.amountEuros} €)", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                                    Text("Méthode de paiement: ${req.paymentMethod} • Numéro: ${req.paymentNumber}", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                                    
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onUpdateWithdrawalStatus(req.id, "En cours d'examen") },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Examen", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                        }
                                        Button(
                                            onClick = { onUpdateWithdrawalStatus(req.id, "Payé") },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Payer", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                        }
                                        Button(
                                            onClick = { onUpdateWithdrawalStatus(req.id, "Rejeté") },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Rejeter", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Gestion des Utilisateurs", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    
                    OutlinedTextField(
                        value = userSearchText,
                        onValueChange = { userSearchText = it },
                        label = { Text("Rechercher un utilisateur par nom", color = Color.Gray) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.LightGray) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.LightGray,
                            focusedBorderColor = Color(0xFFFBBF24),
                            unfocusedBorderColor = Color.Gray
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                        val filteredUsers = registeredUsers.filter { it.name.lowercase().contains(userSearchText.lowercase()) }
                        items(filteredUsers) { user ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(user.profileEmoji, fontSize = 24.sp)
                                        Column {
                                            Text(user.name, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text("${user.email} • Solde: ${user.coins}", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                                            Text("Statut: ${user.status}", color = if (user.status == "Actif") Color(0xFF10B981) else Color(0xFFEF4444), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (user.status == "Actif") {
                                            TextButton(onClick = { user.status = "Suspendu" }) {
                                                Text("Suspendre", color = Color(0xFFFBBF24), style = MaterialTheme.typography.bodySmall)
                                            }
                                        } else {
                                            TextButton(onClick = { user.status = "Actif" }) {
                                                Text("Réactiver", color = Color(0xFF10B981), style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Configuration des Récompenses d'Application", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            
                            // Ad Reward config
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Récompense de visionnage publicité (Coins)", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = rewardPerAd.toFloat(),
                                        onValueChange = { onUpdateAdReward(it.toInt()) },
                                        valueRange = 1f..50f,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("$rewardPerAd Coins", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                                }
                            }

                            // Referral configuration bonus
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Récompense de parrainage ami (Coins)", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = rewardPerReferral.toFloat(),
                                        onValueChange = { onUpdateReferralReward(it.toInt()) },
                                        valueRange = 1f..100f,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("$rewardPerReferral Coins", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                                }
                            }

                            Text("Récompenses quotidiennes J1..J7 Jours :", color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                dailyRewardsAmounts.forEachIndexed { i, amt ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(8.dp))
                                            .padding(6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("J${i+1}", color = Color.Gray, fontSize = 9.sp)
                                            Text("$amt", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dynamic User Rewards catalog editor
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("📖 Catalogue des Moyens de Retrait & Tarification", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Modifiez ci-dessous le nom, la valeur d'échange en Euros (€) et le coût en pièces (Coins) requis par l'utilisateur final. Les modifications s'appliquent immédiatement !", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)

                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                rewardItems.forEach { reward ->
                                    var tempName by remember(reward) { mutableStateOf(reward.name) }
                                    var tempCostText by remember(reward) { mutableStateOf(reward.coinCost.toString()) }
                                    var tempValueText by remember(reward) { mutableStateOf(reward.valueEuros.toString()) }
                                    val isModified = tempName != reward.name || tempCostText != reward.coinCost.toString() || tempValueText != reward.valueEuros.toString()

                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                                        border = BorderStroke(1.dp, if (isModified) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.05f)),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text(reward.logoEmoji, fontSize = 20.sp)
                                                    Column {
                                                        Text("ID: ${reward.id}", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                                                        Text(reward.name, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                                    }
                                                }
                                                if (isModified) {
                                                    Box(
                                                        modifier = Modifier
                                                            .background(Color(0xFFFEF3C7), RoundedCornerShape(6.dp))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("Modifié", color = Color(0xFFD97706), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                                                    }
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(6.dp))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("Actif", color = Color(0xFF10B981), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = tempName,
                                                    onValueChange = { tempName = it },
                                                    label = { Text("Nom d'affichage", color = Color.Gray, fontSize = 9.sp) },
                                                    singleLine = true,
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedTextColor = Color.White,
                                                        unfocusedTextColor = Color.LightGray,
                                                        focusedBorderColor = Color(0xFFFBBF24),
                                                        unfocusedBorderColor = Color.Gray
                                                    ),
                                                    modifier = Modifier.weight(1.4f)
                                                )

                                                OutlinedTextField(
                                                    value = tempCostText,
                                                    onValueChange = { tempCostText = it },
                                                    label = { Text("Coût (Coins)", color = Color.Gray, fontSize = 9.sp) },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedTextColor = Color.White,
                                                        unfocusedTextColor = Color.LightGray,
                                                        focusedBorderColor = Color(0xFFFBBF24),
                                                        unfocusedBorderColor = Color.Gray
                                                    ),
                                                    modifier = Modifier.weight(1.1f)
                                                )

                                                OutlinedTextField(
                                                    value = tempValueText,
                                                    onValueChange = { tempValueText = it },
                                                    label = { Text("Valeur (€)", color = Color.Gray, fontSize = 9.sp) },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedTextColor = Color.White,
                                                        unfocusedTextColor = Color.LightGray,
                                                        focusedBorderColor = Color(0xFFFBBF24),
                                                        unfocusedBorderColor = Color.Gray
                                                    ),
                                                    modifier = Modifier.weight(0.9f)
                                                )
                                            }

                                            if (isModified) {
                                                Button(
                                                    onClick = {
                                                        val finalCost = tempCostText.toIntOrNull() ?: reward.coinCost
                                                        val finalValue = tempValueText.toDoubleOrNull() ?: reward.valueEuros
                                                        onUpdateRewardItem(reward.id, tempName, finalCost, finalValue)
                                                        Toast.makeText(context, "Récompense ${reward.id} mise à jour !", Toast.LENGTH_SHORT).show()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(Icons.Default.Done, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                        Text("Enregistrer les configurations", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Intégrations APIs & Régies Publicitaires", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Configurez ici les clés de production pour Google AdMob et les API de vos applications partenaires (Offre-walls, CPI, etc.).", color = Color.Gray, style = MaterialTheme.typography.bodySmall)

                    var tempAdmobAppId by remember { mutableStateOf(admobAppId) }
                    var tempAdmobAdUnitId by remember { mutableStateOf(admobAdUnitId) }
                    var tempPartnerApiKey by remember { mutableStateOf(partnerApiKey) }
                    var tempPartnerPostbackUrl by remember { mutableStateOf(partnerPostbackUrl) }
                    var tempAdminPin by remember { mutableStateOf(adminSecurityPin) }
                    var tempFirebaseApiKey by remember { mutableStateOf(firebaseApiKey) }
                    var tempFirebaseProjectId by remember { mutableStateOf(firebaseProjectId) }
                    var tempFirebaseAppId by remember { mutableStateOf(firebaseAppId) }
                    var tempIsFirebaseRealtime by remember { mutableStateOf(isFirebaseRealtime) }

                    // Card for Security Controls
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("🛡️ Sécurité & Code PIN Admin (SmileyShield)", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text("Modifiez le code PIN de sécurité requis pour accéder à cet espace administrateur.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)

                            OutlinedTextField(
                                value = tempAdminPin,
                                onValueChange = { tempAdminPin = it },
                                label = { Text("Code PIN d'accès (chiffres)", color = Color.Gray) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Card for Google AdMob Configuration
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("🎥 Intégration Google AdMob", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text("Ces identifiants connectent l'application aux serveurs d'annonces réelles de Google lors de la publication.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)

                            OutlinedTextField(
                                value = tempAdmobAppId,
                                onValueChange = { tempAdmobAppId = it },
                                label = { Text("AdMob App ID", color = Color.Gray) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = tempAdmobAdUnitId,
                                onValueChange = { tempAdmobAdUnitId = it },
                                label = { Text("AdMob Unit ID (Vidéo Récompensée)", color = Color.Gray) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Card for Firebase Configuration
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🔥 Base de Données Firebase", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = tempIsFirebaseRealtime,
                                    onCheckedChange = { tempIsFirebaseRealtime = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFF10B981),
                                        checkedTrackColor = Color(0xFF10B981).copy(alpha = 0.5f)
                                    )
                                )
                            }
                            Text("Statut Firebase : $firebaseInitStatus", color = if (firebaseInitStatus == "Initialisé avec succès") Color(0xFF10B981) else Color(0xFFFBBF24), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("Une fois activé, l'inscription et la connexion s'effectuent sur vos serveurs Firebase réels en arrière-plan. Sinon, la plateforme utilise une base de simulation (Sandbox).", color = Color.Gray, style = MaterialTheme.typography.bodySmall)

                            OutlinedTextField(
                                value = tempFirebaseApiKey,
                                onValueChange = { tempFirebaseApiKey = it },
                                label = { Text("Clé d'API Web (Web API Key)", color = Color.Gray) },
                                singleLine = true,
                                enabled = tempIsFirebaseRealtime,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = tempFirebaseProjectId,
                                onValueChange = { tempFirebaseProjectId = it },
                                label = { Text("ID de Projet (Project ID)", color = Color.Gray) },
                                singleLine = true,
                                enabled = tempIsFirebaseRealtime,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = tempFirebaseAppId,
                                onValueChange = { tempFirebaseAppId = it },
                                label = { Text("ID d'Application (App ID)", color = Color.Gray) },
                                singleLine = true,
                                enabled = tempIsFirebaseRealtime,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Card for Partner Applications & API Integration Configuration
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("🔌 Applications Partenaires (Offre-Walls / Postback)", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text("Configurez la clé d'API secrète et l'URL de notification (postback) pour attribuer automatiquement les pièces gagnées par d'autres applications.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)

                            OutlinedTextField(
                                value = tempPartnerApiKey,
                                onValueChange = { tempPartnerApiKey = it },
                                label = { Text("Clé d'API Partenaire (Partner Key)", color = Color.Gray) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = tempPartnerPostbackUrl,
                                onValueChange = { tempPartnerPostbackUrl = it },
                                label = { Text("URL de Postback de validation", color = Color.Gray) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Save Button
                    Button(
                        onClick = {
                            onUpdateAdminPin(tempAdminPin)
                            onUpdateAdmobAppId(tempAdmobAppId)
                            onUpdateAdmobAdUnitId(tempAdmobAdUnitId)
                            onUpdatePartnerApiKey(tempPartnerApiKey)
                            onUpdatePartnerPostbackUrl(tempPartnerPostbackUrl)
                            onUpdateFirebaseApiKey(tempFirebaseApiKey)
                            onUpdateFirebaseProjectId(tempFirebaseProjectId)
                            onUpdateFirebaseAppId(tempFirebaseAppId)
                            onUpdateIsFirebaseRealtime(tempIsFirebaseRealtime)
                            Toast.makeText(context, "💾 Configurations API, AdMob & Firebase sauvegardées !", Toast.LENGTH_LONG).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Done, contentDescription = null, tint = Color.White)
                            Text("Enregistrer les configurations", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                5 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Diffuseur de Notifications Push Globales", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Envoyer une notification push ou campagne de parrainage immédiate à tous les utilisateurs.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)

                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = notificationTitle,
                                onValueChange = { notificationTitle = it },
                                label = { Text("Titre de la notification", color = Color.Gray) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = notificationMessage,
                                onValueChange = { notificationMessage = it },
                                label = { Text("Message descriptif", color = Color.Gray) },
                                singleLine = false,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.LightGray,
                                    focusedBorderColor = Color(0xFFFBBF24),
                                    unfocusedBorderColor = Color.Gray
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                            )

                            Button(
                                onClick = {
                                    if (notificationTitle.trim().isNotEmpty() && notificationMessage.trim().isNotEmpty()) {
                                        onTriggerGlobalNotification(notificationTitle, notificationMessage)
                                        notificationTitle = ""
                                        notificationMessage = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFBBF24))
                            ) {
                                Text("Envoyer la Notification", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedPointsDisplay(userCoins: Int, modifier: Modifier = Modifier) {
    var previousCoins by remember { mutableStateOf(userCoins) }
    var scale by remember { mutableStateOf(1f) }
    val animatedScale by animateFloatAsState(
        targetValue = scale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "scale"
    )
    
    // Smooth coin rolling animation
    val animatedCoins by animateIntAsState(
        targetValue = userCoins,
        animationSpec = tween(durationMillis = 1000),
        label = "coins"
    )

    // Floating text change popups list
    val coinChanges = remember { mutableStateListOf<Pair<Long, Int>>() }

    LaunchedEffect(userCoins) {
        val diff = userCoins - previousCoins
        if (diff != 0) {
            // Trigger scale bounce
            scale = 1.18f
            delay(100)
            scale = 1f
            
            // Add a floating text popup
            val timestamp = System.currentTimeMillis()
            coinChanges.add(timestamp to diff)
            
            // Clean up popup after animation finishes
            delay(1500)
            coinChanges.removeIf { it.first == timestamp }
        }
        previousCoins = userCoins
    }

    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.scale(animatedScale)
        ) {
            Text(
                String.format("%,d", animatedCoins),
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 36.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    stringResource(R.string.coins_unit),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
            }
        }

        // Render any active floating gain/loss text overlays
        coinChanges.forEach { (timestamp, diff) ->
            key(timestamp) {
                FloatingChangeText(diff = diff)
            }
        }
    }
}

@Composable
fun FloatingChangeText(diff: Int) {
    var visible by remember { mutableStateOf(true) }
    val offsetAnim by animateFloatAsState(
        targetValue = if (visible) -36f else -72f,
        animationSpec = tween(durationMillis = 1200),
        label = "offset"
    )
    val alphaAnim by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 1200),
        label = "alpha"
    )

    LaunchedEffect(Unit) {
        // Start moving immediately
        visible = false
    }

    Box(
        modifier = Modifier
            .offset(x = 60.dp, y = offsetAnim.dp)
            .alpha(alphaAnim)
            .background(
                color = if (diff > 0) Color(0xFF10B981) else Color(0xFFEF4444),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (diff > 0) "+$diff" else "$diff",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Black,
            fontSize = 12.sp
        )
    }
}

// ==========================================
// LOGIN & SIGNUP SCREEN WITH FIREBASE / BACKEND FALLBACK
// ==========================================
@Composable
fun LoginScreen(
    isFirebaseRealtime: Boolean,
    isFirebaseLoaded: Boolean,
    firebaseStatusText: String,
    onLogin: (String, String, (Boolean, String) -> Unit) -> Unit,
    onRegister: (String, String, String, (Boolean, String) -> Unit) -> Unit,
    onConfigureSimulationKey: (String, String, String, Boolean) -> Unit,
    registeredUsers: List<SmileyUser>
) {
    var isSignUpMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    
    // Quick Demo Credentials Picker
    var showDemoPicker by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B)))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // App Branding Logo
            Text("😊", fontSize = 64.sp)
            Text(
                text = "SmileyReward",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = Color(0xFFFBBF24),
                letterSpacing = (-1.5).sp
            )
            Text(
                text = "Regardez des pubs, accomplissez des missions et encaissez du Cash réel !",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            // Connection Mode Banner Info
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isFirebaseRealtime && isFirebaseLoaded) Color(0xFF065F46).copy(alpha = 0.2f) else Color(0xFFD97706).copy(alpha = 0.15f)
                ),
                border = BorderStroke(
                    1.dp,
                    if (isFirebaseRealtime && isFirebaseLoaded) Color(0xFF10B981) else Color(0xFFFBBF24).copy(alpha = 0.5f)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isFirebaseRealtime && isFirebaseLoaded) "🛡️ REAL FIREBASE" else "💡 DIRECT DEMO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isFirebaseRealtime && isFirebaseLoaded) Color(0xFF34D399) else Color(0xFFFBBF24)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isFirebaseRealtime && isFirebaseLoaded) "Synchronisé sur votre projet Firebase." else "Base locale active. Utilisez un compte de test ci-dessous !",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Real login / Register Form
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = if (isSignUpMode) "Créer un compte" else "Connexion Sécurisée",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    if (isSignUpMode) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; errorMessage = "" },
                            label = { Text("Votre Nom complet", color = Color.Gray) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.LightGray,
                                focusedBorderColor = Color(0xFFFBBF24),
                                unfocusedBorderColor = Color.Gray
                            ),
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = Color.Gray) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; errorMessage = "" },
                        label = { Text("Adresse email", color = Color.Gray) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.LightGray,
                            focusedBorderColor = Color(0xFFFBBF24),
                            unfocusedBorderColor = Color.Gray
                        ),
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = Color.Gray) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; errorMessage = "" },
                        label = { Text("Mot de passe", color = Color.Gray) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.LightGray,
                            focusedBorderColor = Color(0xFFFBBF24),
                            unfocusedBorderColor = Color.Gray
                        ),
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Gray) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isSignUpMode) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it; errorMessage = "" },
                            label = { Text("Confirmer le mot de passe", color = Color.Gray) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.LightGray,
                                focusedBorderColor = Color(0xFFFBBF24),
                                unfocusedBorderColor = Color.Gray
                            ),
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Gray) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Alerts
                    if (errorMessage.isNotEmpty()) {
                        Text(errorMessage, color = Color(0xFFF87171), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    if (successMessage.isNotEmpty()) {
                        Text(successMessage, color = Color(0xFF34D399), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }

                    // Submission Button
                    Button(
                        onClick = {
                            if (email.trim().isEmpty() || password.trim().isEmpty()) {
                                errorMessage = "Veuillez renseigner tous les champs !"
                                return@Button
                            }
                            if (isSignUpMode && name.trim().isEmpty()) {
                                errorMessage = "Veuillez renseigner votre nom !"
                                return@Button
                            }
                            if (isSignUpMode && password != confirmPassword) {
                                errorMessage = "Les mots de passe ne correspondent pas !"
                                return@Button
                            }

                            isLoading = true
                            if (isSignUpMode) {
                                onRegister(name.trim(), email.trim(), password.trim()) { success, reason ->
                                    isLoading = false
                                    if (success) {
                                        successMessage = reason
                                    } else {
                                        errorMessage = reason
                                    }
                                }
                            } else {
                                onLogin(email.trim(), password.trim()) { success, reason ->
                                    isLoading = false
                                    if (success) {
                                        successMessage = reason
                                    } else {
                                        errorMessage = reason
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFBBF24)),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading
                    ) {
                        if (isLoading) {
                            Text("Validation en cours...", color = Color.Black, fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                text = if (isSignUpMode) "S'inscrire s'il vous plaît" else "Se connecter",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Toggle Link
                    TextButton(
                        onClick = {
                            isSignUpMode = !isSignUpMode
                            errorMessage = ""
                            successMessage = ""
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = if (isSignUpMode) "Déjà un compte ? Connectez-vous" else "Nouveau sur SmileyReward ? Inscrivez-vous gratuitement !",
                            color = Color(0xFF60A5FA),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Quick Demo Accounts Panel
            if (!isFirebaseRealtime || !isFirebaseLoaded) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🔑 Comptes Démo Disponibles", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showDemoPicker = !showDemoPicker }) {
                                Text(if (showDemoPicker) "Masquer" else "Afficher", color = Color(0xFF60A5FA), style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        if (showDemoPicker) {
                            Text("Voici des exemples de comptes synchronisés par défaut dans la base du simulateur pour tester différents statuts de ban/solde :", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                registeredUsers.forEach { user ->
                                    Button(
                                        onClick = {
                                            email = user.email
                                            password = "password"
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(user.profileEmoji)
                                                Column {
                                                    Text(user.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    Text(user.email, color = Color.Gray, fontSize = 9.sp)
                                                }
                                            }
                                            Text(
                                                text = "${user.coins} Coins (${user.status})",
                                                color = if (user.status == "Banni") Color(0xFFEF4444) else if (user.status == "Suspendu") Color(0xFFF59E0B) else Color(0xFF10B981),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
