package dev.hermeskotlin.ui.signin

/** A way in a gateway can offer, in the order the page prefers them. [asks]: it has something to fill in, the others are a tap. */
internal enum class SignInWay(val asks: Boolean) { Password(true), Browser(false), SessionToken(true), Tailnet(false) }

/**
 * How the sign-in page sets out the ways a gateway offers: the likeliest, its [lead], with the page's one lit key, and
 * the [others] as rows of their own.
 */
internal class SignInPlan(val lead: SignInWay?, val others: List<SignInWay>) {
    /**
     * What went wrong goes on the lead's own field when nothing else could have failed. With several ways in, the page
     * says it once, at the way that was tried.
     */
    val errorOnField: Boolean get() = others.isEmpty() && lead?.asks == true
}

/**
 * The [SignInPlan] for a gateway's [methods]. [takesToken]: the page has a field for a session token. [tokenGiven]: a
 * setup link has filled it in, which makes it the likeliest way in.
 */
internal fun signInPlan(methods: SignInMethods, takesToken: Boolean, tokenGiven: Boolean = false): SignInPlan {
    val offered = listOfNotNull(
        SignInWay.Password.takeIf { methods.password },
        SignInWay.Browser.takeIf { methods.browser },
        SignInWay.SessionToken.takeIf { methods.sessionToken && takesToken },
        SignInWay.Tailnet.takeIf { methods.tailnet },
    )
    val lead = SignInWay.SessionToken.takeIf { tokenGiven && it in offered } ?: offered.firstOrNull()
    // The one that opens its fields under its row goes last: opened, it moves nothing.
    return SignInPlan(lead, others = (offered - setOfNotNull(lead)).sortedBy { it.asks })
}
