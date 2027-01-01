package com.pocketgrimoire.v2.nativeapp

import java.text.Normalizer
import java.util.Locale
import java.util.Random
import kotlin.math.abs

/** Interpreter for explicit setup clauses rather than a list of character IDs.
 *
 * The rule grammar deliberately recognizes only bounded, auditable statements.
 * Unknown conditions remain Storyteller decisions. Setup descriptions are not
 * executable instructions; ordinary character abilities may still require
 * judgment, placement, or disguises. Never equate a matching count with a
 * complete ruling on an ability. */
object SetupPolicy {
    data class Role(val id:String,val name:String,val team:String,val ability:String,val setup:Boolean)
    enum class Structure { STANDARD, NO_EVIL, NO_DEMON, BABYSAT_DEMON, LEGION, CHOSEN_MINIONS, LINE_MINIONS }
    data class Rule(
        val deltas:Set<Int> = setOf(0),
        val absoluteOutsiders:Boolean = false,
        val absoluteValues:Set<Int>? = null,
        val minions:Int = 0,
        val demons:Int = 0,
        val noDemon:Boolean = false,
        val noEvil:Boolean = false,
        val required:Set<String> = emptySet(),
        val manual:List<String> = emptyList(),
        val structure:Structure = Structure.STANDARD,
        val floorOutsider:Boolean = false,
        val optionalCopies:Int = 0,
        val automaticChoice:Boolean = false
    ) {
        val autoSafe get()=(manual.isEmpty()&&!absoluteOutsiders||automaticChoice)&&minions==0&&demons==0&&!noDemon&&!noEvil
    }
    private val bracket=Regex("""\[([^\]]+)]""")
    private val outsiderChoices=Regex("""^([+-]?\s*\d{1,2}|[+-]?\s*\d{1,2}\s+(?:or|to)\s+[+-]?\s*\d{1,2})\s+outsiders?\.?$""")
    private val amount=Regex("""^([+-])\s*(\d{1,2})\s+(minions?|demons?)\.?$""")
    private val required=Regex("""^\+\s*the\s+(.+?)\.?$""")
    private val villageCopies=Regex("""^\+\s*0\s+to\s+\+\s*\d+\s+(.+?)\.\s*1 of the extras is drunk\.?$""")
    private val evilAlignment=Regex("""^\d+\s+(townsfolk|outsiders?|minions?|demons?)\s+(is|are)\s+(good|evil)\.?$""")
    private val deception=Regex("""(?i)\b(?:you (?:do not know|don't know|think) you are|you are unaware you are)\b""")
    private fun normal(text:String)=text.lowercase(Locale.ROOT).replace('’','\'').trim().replace(Regex("""\s+""")," ")
    private fun key(text:String)=Normalizer.normalize(normal(text),Normalizer.Form.NFKC).filter{it.isLetterOrDigit()}
    @JvmStatic fun pairKey(a:String,b:String)=if(a<b)"$a|$b" else "$b|$a"
    private fun range(a:Int,b:Int)=if(a<=b)(a..b).toSet()else(b..a).toSet()
    private fun combine(a:Set<Int>,b:Set<Int>)=a.flatMap{x->b.map{x+it}}.filter{it in -30..30}.toSet()

    @JvmStatic fun parse(role:Role):Rule {
        val clauses=bracket.findAll(role.ability).map{normal(it.groupValues[1])}.toList()
        var deltas=setOf(0);var absolute=false;var absoluteValues:Set<Int>?=null;var minions=0;var demons=0;var noDemon=false;var noEvil=false;var structure=Structure.STANDARD;var floor=false;var copiesAllowed=0
        val requirements=linkedSetOf<String>()
        val manual=linkedSetOf<String>()
        if(deception.containsMatchIn(role.ability))manual += "Assign the character and any shown role manually."
        for(clause in clauses) {
            // A compound setup may combine independent explicit clauses.
            // Free-text trailing sentences are retained as manual requirements.
            val options=outsiderChoices.matchEntire(clause)
            val change=amount.matchEntire(clause)
            val dependency=required.matchEntire(clause)
            val copies=villageCopies.matchEntire(clause)
            when {
                options!=null -> {
                    val components=options.groupValues[1].split(Regex("""\s+(?:or|to)\s+"""))
                    val tokens=components.mapNotNull{it.replace(" ","").toIntOrNull()}
                    if(tokens.isEmpty()||tokens.any{abs(it)>15})manual += "Unresolved outsider modification: $clause"
                    else {
                        val values=if(" to " in clause&&tokens.size==2)range(tokens.first(),tokens.last()) else tokens.toSet()
                        if(components.any{it.trim().firstOrNull() !in listOf('+','-')}) {
                            // Absolute numeric clauses are not additive.
                            if(components.all{it.trim().firstOrNull() !in listOf('+','-')}) {
                                absolute=true;absoluteValues=values;manual += "Check the specified starting Outsider count."
                            } else manual += "Review the ambiguous Outsider modification: $clause"
                        } else deltas=combine(deltas,values)
                    }
                }
                clause.matches(Regex("""^[x]\s+outsiders?\.?$""")) -> {
                    absolute=true;manual += "Choose the number of Outsiders and corresponding setup value."
                }
                clause.contains("-? to +? outsiders") -> {
                    deltas=combine(deltas,(-15..15).toSet());manual += "Choose the permitted Outsider adjustment."
                    // Some complex demons specify a minion adjustment in the same bracket.
                    Regex("""(?:^|\.\s*)([+-])\s*(\d{1,2})\s+minions?(?:\.|$)""").find(clause)?.let{
                        val m=it.groupValues[2].toIntOrNull()?:0;if(m<=15)minions+=if(it.groupValues[1]=="+")m else -m
                    }
                    if(clause.contains("evil characters are in a line")){structure=Structure.LINE_MINIONS;manual += "Draw without Minions, then assign the extra Minion and the other Minions in a continuous line with the Demon in the middle."}
                    if(clause.contains("you choose which players are which minions")){structure=Structure.CHOSEN_MINIONS;manual += "Draw without Minions. The Demon chooses unique script Minions and their players on night one."}
                }
                change!=null -> {
                    val n=change.groupValues[2].toInt()*(if(change.groupValues[1]=="+")1 else -1)
                    if(abs(n)>15)manual += "Unresolved team modification: $clause"
                    else if(change.groupValues[3].startsWith("minion"))minions+=n else demons+=n
                    // A Demon that is babysat by Minions is not a separate starting player.
                    val ability=normal(role.ability)
                    if(role.team=="demon"&&minions>0&&ability.contains("babysits")&&ability.contains("is the demon")){noDemon=true;structure=Structure.BABYSAT_DEMON}
                    manual += "Review the modified starting teams."
                }
                clause=="no evil characters" -> {noEvil=true;structure=Structure.NO_EVIL;manual += "No evil starting characters; choose any good-team composition."}
                clause=="no demon" -> {noDemon=true;structure=Structure.NO_DEMON;manual += "No starting Demon. Resolve the later Demon assignment during the game."}
                dependency!=null -> {
                    val partner=key(dependency.groupValues[1]);requirements+=partner
                    // Huntsman replaces a Townsfolk only when Damsel was not already
                    // in the normal bag. Either the ordinary or +1 Outsider split is legal.
                    if(role.id=="huntsman"&&partner=="damsel")deltas=combine(deltas,setOf(0,1))
                }
                copies!=null&&key(copies.groupValues[1])==key(role.name+"s") -> {
                    copiesAllowed=2
                }
                evilAlignment.matches(clause) -> manual += "Assign the required starting alignment; character type counts do not change."
                clause=="most players are legion" -> {structure=Structure.LEGION;manual+="Replace the ordinary evil team with a majority of Legion tokens; duplicates are required."}
                clause=="you neighbor the demon" -> manual+="Place the Marionette directly beside the Demon and use a concealed good role."
                else -> manual += "Review this setup condition: $clause"
            }
        }
        if(clauses.isEmpty()&&role.setup){
            if(normal(role.ability).matches(Regex("""there might be (?:1|one) extra or (?:1|one) fewer outsiders? in play\.?"""))) deltas=combine(deltas,setOf(-1,0,1))
            else manual += when(role.id){
                "gardener"->"The Storyteller assigns the seating order and roles instead of a concealed draw."
                "pope"->"Prepare duplicate good tokens and review any matching bluffs or changed Outsider counts."
                "tor"->"Do not reveal roles or alignment to players until they die."
                "deusexfiasco"->"Declare the Fabled rule before play."
                "bootlegger"->"Declare the custom character or rule before drawing."
                else->"Review the character's setup ability."
            }
        }
        if(deltas.isEmpty()){deltas=setOf(0);manual += "Setup adjustments exceed supported bounds."}
        if(role.id=="vigormortis"&&-1 in deltas){floor=true}
        if(role.id=="revolutionary")manual+="Agree on two neighboring, same-alignment players before drawing; both must consent."
        if(role.id=="spiritofivory")manual+="Track the one-extra-evil-player cap, including alignment changes during setup."
        if(role.id=="pope")absolute=true
        return Rule(deltas,absolute,absoluteValues,minions,demons,noDemon,noEvil,requirements,manual.toList(),structure,floor,copiesAllowed,role.id=="xaan"&&absolute&&absoluteValues==null)
    }

    /** Every permissible starting split, rather than interpreting a choice as
     * a fixed number. Structural changes are deliberately not inferred from
     * an in-game alignment (a role type remains its type). */
    @JvmStatic fun variants(base:IntArray,adjust:Int,roles:List<Role>):List<IntArray>{
        if(base.size!=5||base.any{it<0})return emptyList()
        val rules=roles.map(::parse)
        val regular=base.sum()-base[4]
        val structural=rules.map{it.structure}.filter{it!=Structure.STANDARD}.distinct()
        if(structural.size>1)return emptyList()
        val mode=structural.firstOrNull()?:Structure.STANDARD
        val minions=base[2]+rules.sumOf{it.minions};val demons=base[3]+rules.sumOf{it.demons}
        val evilChoices=when(mode){
            Structure.NO_EVIL->listOf(0 to 0)
            Structure.LEGION->((regular/2+1) until regular).map{0 to it}
            Structure.NO_DEMON,Structure.BABYSAT_DEMON->listOf(minions to 0)
            // Both pre-N1 draw counts and deliberately preassigned Storyteller
            // games can be represented; warning clearly describes actual sequence.
            Structure.CHOSEN_MINIONS,Structure.LINE_MINIONS->listOf(0 to demons,minions to demons).distinct()
            Structure.STANDARD->listOf(minions to demons)
        }
        val deltaRules=rules.filterNot{it.floorOutsider}
        val possible=deltaRules.fold(setOf(0)){a,r->combine(a,r.deltas)}
        val floor=rules.count{it.floorOutsider}
        val explicitAbsolute=rules.mapNotNull{it.absoluteValues}.reduceOrNull{a,b->a.intersect(b)}
        return evilChoices.flatMap{(m,d)->
            val good=regular-m-d
            if(m<0||d<0||good<0)return@flatMap emptyList()
            val allowed=when{
                mode in setOf(Structure.NO_EVIL,Structure.LEGION)->(0..good).toSet()
                explicitAbsolute!=null->explicitAbsolute
                rules.any{it.absoluteOutsiders}->(0..good).toSet()
                else->possible.map{(base[1]+adjust+it).let{n->if(n>=0)maxOf(0,n-floor)else n}}.toSet()
            }
            allowed.filter{it in 0..good}.sorted().map{n->intArrayOf(good-n,n,m,d,base[4])}
        }.distinctBy{it.toList()}
    }
    /** Prefer a completed legal split, then the normal distribution.
     * The UI exposes every legal choice; no automatic tie silently fixes it. */
    @JvmStatic fun target(base:IntArray,adjust:Int,roles:List<Role>,actual:IntArray):IntArray{
        val variants=variants(base,adjust,roles)
        return variants.minWithOrNull(compareBy<IntArray>{
            if(it.contentEquals(actual))0 else 1
        }.thenBy{abs(it[1]-actual[1])+abs(it[2]-actual[2])+abs(it[3]-actual[3])}
          .thenBy{abs(it[1]-(base[1]+adjust))+abs(it[2]-base[2])+abs(it[3]-base[3])})
          ?:base.copyOf()
    }
    @JvmStatic fun isLegal(base:IntArray,adjust:Int,roles:List<Role>,actual:IntArray)=
        variants(base,adjust,roles).any{it.contentEquals(actual)}
    @JvmStatic fun review(role:Role,selected:List<Role>):List<String>{
        val rule=parse(role)
        val names=selected.flatMap{listOf(key(it.name),key(it.id))}.toSet()
        return rule.manual+
            (if(rule.required.any{it !in names})listOf("Required partner missing: "+rule.required.filter{it !in names}.joinToString())else emptyList())+
            (if(rule.optionalCopies>0 && selected.count{it.id==role.id}>1)listOf("Choose exactly one extra Village Idiot to be drunk; at most "+(rule.optionalCopies+1)+" copies.")else emptyList())
    }

    private data class Candidate(val role:Role,val rule:Rule,val present:Int,val needs:Int)
    private data class State(val delta:Int,val present:Int,val needs:Int,val floor:Int=0,val absolute:Boolean=false)
    private fun enumerateAll(pool:List<Candidate>,count:Int,rng:Random):List<Map<State,List<Role>>> {
        val states=List(count+1){linkedMapOf<State,List<Role>>()}
        states[0][State(0,0,0)]=emptyList()
        val shuffled=ArrayList(pool).also{java.util.Collections.shuffle(it,rng)}
        for(c in shuffled) {
            for(n in count downTo 1) for((s,r) in states[n-1]) for(delta in if(c.rule.floorOutsider)setOf(0)else c.rule.deltas){
                val sum=s.delta+delta
                if(sum !in -30..30)continue
                val next=State(sum,s.present or c.present,s.needs or c.needs,s.floor+(if(c.rule.floorOutsider)1 else 0),s.absolute||c.rule.absoluteOutsiders)
                // Changing traversal order on each sample picks different legal paths.
                if(next !in states[n])states[n][next]=r+c.role
            }
        }
        return states
    }

    private val info=Regex("""\b(?:learn|know|know[s]?|number of)\b""")
    private val protect=Regex("""\b(?:safe|protected|cannot die|can't die|doesn't die|survives?)\b""")
    private val death=Regex("""\b(?:dies?|kill[s]?|death)\b""")
    private val disrupt=Regex("""\b(?:drunk|poison(?:ed|s)?|registers?|false)\b""")
    private val social=Regex("""\b(?:nominat\w+|vot\w+|execut\w+|publicly)\b""")
    private val mutate=Regex("""\b(?:becomes?|change[s]?|swap[s]?|resurrect\w+)\b""")
    private val active=Regex("""\bchoose\b""")
    private val once=Regex("""\b(?:once per game|you start knowing|first night)\b""")
    private fun score(roles:List<Role>,previous:Set<String>,jinxes:Set<String>):Double {
        val regular=roles.filter{it.team!="traveller"}
        val good=regular.filter{it.team=="townsfolk"||it.team=="outsider"}
        val mechanisms=listOf(info,protect,death,disrupt,social,mutate)
        val profiles=good.map{normal(it.ability.substringBefore('['))}
        val coverage=mechanisms.map{m->profiles.count{m.containsMatchIn(it)}}
        val infoCount=coverage.first()
        val variety=coverage.count{it>0}*.75
        // Prefer a varied good team rather than a script-independent tier list.
        val noInfo=if(good.size>=4&&infoCount==0)2.6 else 0.0
        val dominance=coverage.maxOrNull()?.let{maxOf(0.0,it-good.size*.65)}?:0.0
        val agency=if(good.size>=4&&profiles.any{active.containsMatchIn(it)}&&profiles.any{!active.containsMatchIn(it)})1.0 else 0.0
        val timing=if(profiles.any{once.containsMatchIn(it)}&&profiles.any{!once.containsMatchIn(it)})0.65 else 0.0
        val harms=regular.count{it.team=="minion"&&disrupt.containsMatchIn(normal(it.ability))}
        val underInformed=if(harms>=2&&infoCount<2)1.4 else 0.0
        var jinxCount=0
        for(i in regular.indices)for(j in i+1 until regular.size)if(pairKey(regular[i].id,regular[j].id) in jinxes)jinxCount++
        val repeated=regular.count{it.id in previous}
        return variety+agency+timing-noInfo-dominance-underInformed-3.2*jinxCount-1.7*repeated
    }

    /** Best of bounded independently shuffled, count-valid candidates. The
     * scoring is a transparent heuristic, not a guarantee of balance. */
    @JvmStatic fun plan(pool:List<Role>,base:IntArray,adjust:Int,existing:List<String>,jinxes:Set<String>,rng:Random):List<String>? {
        return plan(pool,base,adjust,existing,jinxes,rng,emptyList())
    }

    @JvmStatic fun plan(pool:List<Role>,base:IntArray,adjust:Int,existing:List<String>,jinxes:Set<String>,rng:Random,support:List<Role>,desired:IntArray?=null):List<String>?{
        if(base.size!=5||base.any{it !in 0..20}||base.sum() !in 5..20)return null
        val supportRules=support.map(::parse)
        val supportDeltas=supportRules.filterNot{it.floorOutsider}.fold(setOf(0)){a,r->combine(a,r.deltas)}
        val supportFloor=supportRules.count{it.floorOutsider}
        val fixedMin=base[2]+supportRules.sumOf{it.minions}
        val fixedDem=if(supportRules.any{it.noDemon})0 else base[3]+supportRules.sumOf{it.demons}
        if(fixedMin<0||fixedDem<0||fixedMin+fixedDem>base.sum()-base[4])return null
        val unique=pool.distinctBy{it.id}.filter{it.team in SetupBagPlanner.TEAMS}
        val parsed=unique.associateWith(::parse)
        val keys=unique.flatMap{r->setOf(key(r.name),key(r.id)).map{it to r.id}}.groupBy({it.first},{it.second}).mapValues{it.value.distinct()}
        val dependencies=parsed.values.flatMap{it.required}.distinct().mapNotNull{k->keys[k]?.singleOrNull()}.distinct().take(4)
        val mask=dependencies.withIndex().associate{it.value to (1 shl it.index)}
        val candidates=unique.mapNotNull{role->
            val rule=parsed.getValue(role)
            if(!rule.autoSafe)return@mapNotNull null
            var needs=0
            for(req in rule.required){val bit=keys[req]?.singleOrNull()?.let{mask[it]}?:return@mapNotNull null;needs=needs or bit}
            Candidate(role,rule,mask[role.id]?:0,needs)
        }
        val teams=SetupBagPlanner.TEAMS.map{team->candidates.filter{it.role.team==team}}
        val travellers=linkedSetOf<Role>();val tr=teams[4].map{it.role}
        for(id in existing){val role=tr.firstOrNull{it.id==id};if(role!=null&&travellers.size<base[4])travellers+=role}
        for(role in ArrayList(tr).also{java.util.Collections.shuffle(it,rng)}){if(travellers.size>=base[4])break;travellers+=role}
        if(travellers.size!=base[4])return null
        val good=base.sum()-base[4]-fixedMin-fixedDem
        
        val samples=if(unique.size>70)8 else 18
        val previous=existing.toSet()
        // Retain a best candidate per legal Outsider branch. The final weighted
        // pick preserves meaningful variation instead of always choosing
        // the branch with the easiest/highest-scoring team composition.
        val best=linkedMapOf<Int,Pair<List<Role>,Double>>()
        repeat(samples){
            val tf=enumerateAll(teams[0],minOf(good,teams[0].size),rng)
            val out=enumerateAll(teams[1],minOf(good,teams[1].size),rng)
            val mn=enumerateAll(teams[2],fixedMin,rng)[fixedMin]
            val dm=enumerateAll(teams[3],fixedDem,rng)[fixedDem]
            for((n,os) in out.withIndex()){
                if(desired!=null&&!desired.contentEquals(intArrayOf(good-n,n,fixedMin,fixedDem,base[4])))continue
                val ts=tf.getOrNull(good-n)?:continue
                for((ms,m) in mn)for((ds,d) in dm)for((tsKey,t) in ts)for((osKey,o) in os){
                    val gross=base[1]+adjust+ms.delta+ds.delta+tsKey.delta+osKey.delta
                    val floor=ms.floor+ds.floor+tsKey.floor+osKey.floor+supportFloor
                    val anyAbsolute=ms.absolute||ds.absolute||tsKey.absolute||osKey.absolute||supportRules.any{it.absoluteOutsiders}
                    if(!anyAbsolute&&supportDeltas.none{sd->gross+sd>=0&&maxOf(0,gross+sd-floor)==n})continue
                    val present=ms.present or ds.present or tsKey.present or osKey.present
                    val needs=ms.needs or ds.needs or tsKey.needs or osKey.needs
                    if((present and needs)!=needs)continue
                    val roles=t+o+m+d+travellers
                    val value=score(roles,previous,jinxes)+rng.nextDouble()*2.1
                    if(value>(best[n]?.second?:Double.NEGATIVE_INFINITY))best[n]=roles to value
                }
            }
        }
        if(best.isEmpty())return null
        val duplicateRequired=support.any{it.id=="pope"}
        fun result(candidate:List<Role>):List<String>?{
            if(!duplicateRequired)return candidate.map{it.id}
            val protected= candidate.flatMap{parse(it).required}.toSet()
            fun plain(role:Role)=role.team in setOf("townsfolk","outsider")&&parse(role)==Rule()&&key(role.id) !in protected&&key(role.name) !in protected
            val pairs=ArrayList<Pair<Int,Int>>()
            for(i in candidate.indices)for(j in candidate.indices)if(i!=j&&candidate[i].team==candidate[j].team&&plain(candidate[i])&&plain(candidate[j]))pairs+=i to j
            if(pairs.isEmpty())return null
            val (from,to)=pairs[rng.nextInt(pairs.size)]
            return candidate.mapIndexed{i,r->if(i==from)candidate[to].id else r.id}
        }
        val peak=best.values.maxOf{it.second}
        val weights=best.values.map{kotlin.math.exp((it.second-peak)/2.2)}
        var choice=rng.nextDouble()*weights.sum()
        for((i,candidate) in best.values.withIndex()){
            choice-=weights[i]
            if(choice<=0)return result(candidate.first)
        }
        return result(best.values.last().first)
    }
}
