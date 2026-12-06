package org.echno.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// "Clear Site": navy ink and actions on a cool, near-white ground, with white cards set off by a
// hairline. Amber marks progress and the section in view, never a button or thin text on white (it
// fails contrast); AmberText is the darker shade for when amber has to be text. Status colours
// (green, amber, red, blue) each come with a pale tint for the pill or tile behind them. Violet is
// not a status: it only sets some Menu icon tiles apart from the blue ones.

// Brand colour, sampled from the echno logo artwork.
val EchnoNavy = Color(0xFF183867)
val DuskAmber = Color(0xFFE3A23F)

// Light
val ActionNavy = Color(0xFF13294B)
val SiteGround = Color(0xFFF5F7FB)
val SiteInk = Color(0xFF0F1D33)
val InkMuted = Color(0xFF56647B)
val CardWhite = Color(0xFFFFFFFF)
val CardTrack = Color(0xFFEDF1F7)
val CardRule = Color(0xFFE3E8F0)
val FieldOutline = Color(0xFFC6CFDC)
val NavyTint = Color(0xFFE6EEFA)
val AmberTint = Color(0xFFFDF1DD)
val AmberText = Color(0xFF8A5300)
val SiteGreen = Color(0xFF15803D)
val GreenTint = Color(0xFFE5F5EA)
val SiteRed = Color(0xFFC62B1F)
val RedTint = Color(0xFFFDEBE9)
val SiteBlue = Color(0xFF2160D8)
val BlueTint = Color(0xFFE7EFFD)
val SiteViolet = Color(0xFF4F46BA)
val VioletTint = Color(0xFFECEBFB)

// Dark
val NightGround = Color(0xFF0B1424)
val NightCard = Color(0xFF121E31)
val NightTrack = Color(0xFF1A2940)
val NightRule = Color(0xFF233349)
val NightOutline = Color(0xFF3A4C66)
val NightInk = Color(0xFFEEF2F8)
val NightInkMuted = Color(0xFFA6B2C5)
val NightAction = Color(0xFFB7CBF0)
val NightNavyTint = Color(0xFF203659)
val NightOnNavyTint = Color(0xFFD5E2F8)
val NightAmber = Color(0xFFF0AE4C)
val NightAmberTint = Color(0xFF3B2B12)
val NightGreen = Color(0xFF72D19B)
val NightGreenTint = Color(0xFF15301F)
val NightRed = Color(0xFFFFB4AB)
val NightRedTint = Color(0xFF3D1B18)
val NightBlue = Color(0xFFA3BFFA)
val NightBlueTint = Color(0xFF1B2C4E)
val NightViolet = Color(0xFFB9B4F7)
val NightVioletTint = Color(0xFF27244D)

// Splash tagline: navy on the light artwork; on the dark artwork a lighter grey than the
// logo so the small text stays readable.
val SplashTaglineLight = EchnoNavy
val SplashTaglineDark = Color(0xFFC5CBD3)
