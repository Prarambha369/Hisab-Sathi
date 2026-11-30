package com.prarambha.hisabsathi.domain.irdprize

/** One enrollment as the portal saves it in its own history (localStorage). */
data class PortalEnrollment(
    val couponNumber: String,
    val fiscalYearCode: String,
    val sellerPan: String,
    val billNumber: String,
    /** yyyy-mm-dd (AD), exactly as submitted. */
    val billDate: String,
    val amount: String
)

/**
 * Helpers for the in-app view of prize.ird.gov.np.
 *
 * The app only fills visible text fields of the portal's own form (by their `name`) and reads
 * the portal's own history after the user submits. It never alters requests, never touches the
 * hidden anti-spam field, and never solves the Cloudflare check: the user does that and taps
 * Submit.
 */
object IrdPortal {

    /** localStorage key where the portal keeps its enrollment and claim history. */
    const val HISTORY_KEY = "receipt_prize_public_history_v1"

    /** JavaScript string literal for [value], safe to splice into a script. */
    fun jsString(value: String): String = buildString {
        append('"')
        value.forEach { c ->
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '<' -> append("\\u003c")
                '>' -> append("\\u003e")
                ' ' -> append("\\u2028")
                ' ' -> append("\\u2029")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }

    /**
     * Script that waits up to ~15 s for the form, then sets each field React-style (native
     * setter + input/change event). Evaluates to "filled:<n>" or "missing".
     */
    fun fillScript(fields: Map<String, String>): String {
        val entries = fields.filterValues { it.isNotBlank() }
            .filterKeys { it != "company_website" }
            .entries.joinToString(",") { (k, v) -> "[${jsString(k)},${jsString(v)}]" }
        return """
            (function(){
              var fields=[$entries];
              function setVal(el,v){
                var proto=el.tagName==='SELECT'?HTMLSelectElement.prototype:
                  (el.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype);
                var d=Object.getOwnPropertyDescriptor(proto,'value');
                d.set.call(el,v);
                el.dispatchEvent(new Event(el.tagName==='SELECT'?'change':'input',{bubbles:true}));
              }
              function fill(){
                var n=0;
                fields.forEach(function(f){
                  var el=document.querySelector('[name="'+f[0]+'"]');
                  if(el&&el.type!=='hidden'&&el.type!=='file'){setVal(el,f[1]);n++;}
                });
                return n;
              }
              var tries=0;
              (function wait(){
                if(fill()>0||tries++>30)return;
                setTimeout(wait,500);
              })();
              return document.querySelector('[name="'+fields[0][0]+'"]')?'filled':'waiting';
            })();
        """.trimIndent()
    }

    /** Script returning the portal's raw history JSON (or null). */
    val readHistoryScript: String =
        "(function(){try{return localStorage.getItem(${jsString(HISTORY_KEY)});}catch(e){return null;}})();"

    /** Finds the enrollment for a bill, matching the way the portal compares bills. */
    fun findEnrollment(
        enrollments: List<PortalEnrollment>,
        sellerPan: String,
        billNumber: String
    ): PortalEnrollment? {
        val pan = sellerPan.filter(Char::isDigit)
        val bill = IrdPrizeRules.normalizeBillNumber(billNumber)
        return enrollments.firstOrNull {
            it.couponNumber.isNotBlank() &&
                it.sellerPan.filter(Char::isDigit) == pan &&
                IrdPrizeRules.normalizeBillNumber(it.billNumber) == bill
        }
    }
}
