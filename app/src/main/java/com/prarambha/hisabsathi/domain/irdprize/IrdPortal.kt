package com.prarambha.hisabsathi.domain.irdprize

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** The two forms of the portal, each identified by a field only it has. */
enum class PortalForm(val keyField: String) {
    /** "Enroll bill", shown when the portal opens. */
    ENROLL("bill_number"),

    /** Prize claim, shown after tapping Claim on a coupon in the portal's Winner list. */
    CLAIM("prize_coupon_number")
}

/** What [IrdPortal.fillScript] managed to fill, as reported by the page. */
data class FillStatus(val fieldsFilled: Int, val dateSet: Boolean, val dateManual: Boolean) {
    companion object {
        private val PATTERN = Regex("^filled:(\\d+):date-(set|manual|none)$")

        /** Parses an `evaluateJavascript` result (a JSON string literal) or a raw status. */
        fun parse(jsResult: String?): FillStatus? {
            val raw = jsResult?.trim()?.removeSurrounding("\"") ?: return null
            val m = PATTERN.matchEntire(raw) ?: return null
            val date = m.groupValues[2]
            return FillStatus(m.groupValues[1].toInt(), date == "set", date == "manual")
        }
    }
}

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

    /** Hidden anti-spam field: never filled. */
    private const val HONEYPOT_FIELD = "company_website"

    private val AD_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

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
     * Script that fills one of the portal's forms with [fields] (by `name`) and, for enrollment,
     * sets the bill date in the portal's date picker.
     *
     * The portal is a single-page app that shows one form at a time: enrollment by default, and
     * the claim form only after the user taps Claim on their coupon in the Winner list. Both
     * forms share some field names (`seller_pan_no`, `name`, `address`), so the script waits for
     * a field unique to [form] before filling anything, and keeps watching the page so the claim
     * form is filled as soon as it opens (React mounts a new form each time a tab is opened).
     * Only empty fields are filled, and the date only while the picker still shows its default
     * (today), so the user's corrections and the values the portal sets itself (the claim form's
     * coupon and fiscal year) are kept. [force] overwrites everything ("Fill again").
     *
     * The bill date has no text field: the portal uses its own BS/AD calendar whose value lives in
     * React state. The script calls that picker's own `onChange` with the AD date, exactly what
     * picking the day by hand does. If the picker can't be found (the portal changed), the date is
     * left for the user and the status says `date-manual`.
     *
     * Running it again with the same values is harmless. The script evaluates to the fill status
     * (see [FillStatus.parse]) and stores it in `window.__hisabFillStatus`.
     */
    fun fillScript(
        form: PortalForm,
        fields: Map<String, String>,
        billDate: String? = null,
        force: Boolean = false
    ): String {
        val filled = fields.filter { (k, v) -> v.isNotBlank() && k != HONEYPOT_FIELD }
        val entries = filled.entries.joinToString(",") { (k, v) -> "[${jsString(k)},${jsString(v)}]" }
        val date = billDate?.takeIf { form == PortalForm.ENROLL && AD_DATE.matches(it) }
        // Identifies this set of values, so the same form isn't filled twice with them.
        val id = jsString("${form.keyField}|$entries|${date.orEmpty()}")
        return """
            (function(){
              var w=window;
              w.__hisabFill={id:$id,force:$force,form:${jsString(form.keyField)},date:${date?.let(::jsString) ?: "null"},fields:[$entries]};
              function setVal(el,v){
                var proto=el.tagName==='SELECT'?HTMLSelectElement.prototype:
                  (el.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype);
                Object.getOwnPropertyDescriptor(proto,'value').set.call(el,v);
                el.dispatchEvent(new Event(el.tagName==='SELECT'?'change':'input',{bubbles:true}));
              }
              function datePicker(root){
                var t=root.querySelector('.nepali-date-trigger')||root.querySelector('button[aria-haspopup="dialog"]');
                if(!t)return null;
                var k=Object.keys(t).find(function(x){return x.indexOf('__reactFiber${'$'}')===0;});
                var f=k&&t[k];
                for(var i=0;f&&i<15;i++,f=f.return){
                  var p=f.memoizedProps;
                  if(p&&typeof p.onChange==='function'&&typeof p.value==='string'&&/^\d{4}-\d{2}-\d{2}${'$'}/.test(p.value))return p;
                }
                return null;
              }
              function apply(){
                var c=w.__hisabFill;
                if(!c)return 'stopped';
                var key=document.querySelector('[name="'+c.form+'"]');
                if(!key)return 'waiting';
                var root=key.closest('form')||document.body;
                if(root.__hisabFilled===c.id)return w.__hisabFillStatus;
                root.__hisabFilled=c.id;
                var force=c.force;
                c.force=false;
                var n=0;
                c.fields.forEach(function(f){
                  var el=root.querySelector('[name="'+f[0]+'"]');
                  if(!el||el.type==='hidden'||el.type==='file')return;
                  if(force||!el.value)setVal(el,f[1]);
                  if(el.value)n++;
                });
                var d='none';
                if(c.date){
                  var p=datePicker(root);
                  if(!p||(p.max&&c.date>p.max)){d='manual';}
                  else{
                    if(p.value!==c.date&&(force||!p.max||p.value===p.max))p.onChange(c.date);
                    // props are a snapshot: after onChange p.value is still the old value.
                    d=(p.value===c.date||force||!p.max||p.value===p.max)?'set':'manual';
                  }
                }
                w.__hisabFillStatus='filled:'+n+':date-'+d;
                return w.__hisabFillStatus;
              }
              ${if (force) "document.querySelectorAll('form').forEach(function(f){f.__hisabFilled=null;});" else ""}
              if(!w.__hisabObserver){
                w.__hisabObserver=new MutationObserver(function(){try{apply();}catch(e){}});
                w.__hisabObserver.observe(document.documentElement,{childList:true,subtree:true});
              }
              try{return apply();}catch(e){return 'error';}
            })();
        """.trimIndent()
    }

    /** Stops filling (after the bill is enrolled), so a re-opened form isn't filled again. */
    const val STOP_FILL_SCRIPT: String = "(function(){window.__hisabFill=null;return 'stopped';})();"

    /** Script returning the last fill status, e.g. "filled:6:date-set", or null. */
    const val FILL_STATUS_SCRIPT: String = "(function(){return window.__hisabFillStatus||null;})();"

    /** Script returning the portal's raw history JSON (or null). */
    val readHistoryScript: String =
        "(function(){try{return localStorage.getItem(${jsString(HISTORY_KEY)});}catch(e){return null;}})();"

    /**
     * Parses the result of [readHistoryScript]. `evaluateJavascript` hands back a JSON value, and
     * the history itself is a JSON string inside it. Returns an empty list for anything unexpected.
     */
    fun parseHistory(jsResult: String?): List<PortalEnrollment> {
        if (jsResult.isNullOrBlank()) return emptyList()
        return try {
            val outer = JsonParser.parseString(jsResult)
            val raw = if (outer.isJsonPrimitive && outer.asJsonPrimitive.isString) outer.asString else return emptyList()
            val history = JsonParser.parseString(raw)
            val array = (history as? JsonObject)?.get("enrollments") as? JsonArray ?: return emptyList()
            array.mapNotNull { element ->
                val o = element as? JsonObject ?: return@mapNotNull null
                PortalEnrollment(
                    couponNumber = o.text("couponNumber"),
                    fiscalYearCode = o.text("fiscalYearCode"),
                    sellerPan = o.text("sellerPan"),
                    billNumber = o.text("billNo"),
                    billDate = o.text("billDate"),
                    amount = o.text("paymentAmount")
                )
            }
        } catch (e: RuntimeException) {
            emptyList()
        }
    }

    private fun JsonObject.text(key: String): String {
        val e: JsonElement = get(key) ?: return ""
        if (!e.isJsonPrimitive) return ""
        val p = e.asJsonPrimitive
        // Amounts are numbers in the portal's history: 632.8, not "632.8".
        return if (p.isNumber) p.asBigDecimal.stripTrailingZeros().toPlainString() else p.asString
    }

    /**
     * Finds the enrollment for a bill, matching the way the portal compares bills (seller PAN and
     * bill number). The portal keeps its newest entries first, so the latest submission wins.
     */
    fun findEnrollment(
        enrollments: List<PortalEnrollment>,
        sellerPan: String,
        billNumber: String
    ): PortalEnrollment? {
        val pan = sellerPan.filter(Char::isDigit)
        val bill = IrdPrizeRules.normalizeBillNumber(billNumber)
        if (pan.isEmpty() || bill.isEmpty()) return null
        return enrollments.firstOrNull {
            it.couponNumber.isNotBlank() &&
                it.sellerPan.filter(Char::isDigit) == pan &&
                IrdPrizeRules.normalizeBillNumber(it.billNumber) == bill
        }
    }
}
