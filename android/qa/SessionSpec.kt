import com.nocturne.session.Session
import com.nocturne.session.Session.Action

fun main() {
    val empty = Session(false,false,0,0,1,true,0,true,false,false)
    check(empty.primary == Action.NEW && empty.secondary == Action.IMPORT)
    val active = empty.copy(active=true, playerCount=8,remaining=5,day=2)
    check(active.summary == "Night 2  ·  5 of 8 alive")
    check(active.primary == Action.RESUME && active.secondary == Action.ARCHIVE)
    check(active.copy(inDraw=true).summary == "Draw in progress")
    check(active.copy(canArchive=false).secondary == Action.MANAGE)
    check(active.copy(linked=true).secondary == Action.TOWN)
    check(empty.copy(linked=true).primary == Action.TOWN)
    check(active.copy(recoveryBlocked=true).primary == Action.RECOVER)
    println("Session actions passed")
}
