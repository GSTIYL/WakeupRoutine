package com.wakeupapp.routine

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

data class RoutineState(
    val items: List<RoutineItem> = emptyList(),
    val sessionActive: Boolean = false,
    val sessionStart: Long = 0L,
    val sleepPending: Boolean = false,
    val sleepTarget: Long = 0L,
    val sleepStart: Long = 0L
)

object FirebaseRepo {
    private val db = FirebaseFirestore.getInstance()
    private val docRef = db.collection("wakeup_routine").document("state")

    private fun parseItems(raw: List<Map<String, Any>>?): List<RoutineItem> {
        return (raw ?: emptyList()).map {
            RoutineItem(
                id = it["id"] as? String ?: "",
                label = it["label"] as? String ?: "",
                offsetMin = ((it["offsetMin"] as? Long) ?: 0L).toInt(),
                vibrate = it["vibrate"] as? Boolean ?: true
            )
        }
    }

    fun listen(onChange: (RoutineState) -> Unit): ListenerRegistration {
        return docRef.addSnapshotListener { snapshot, _ ->
            if (snapshot != null && snapshot.exists()) {
                @Suppress("UNCHECKED_CAST")
                val items = parseItems(snapshot.get("items") as? List<Map<String, Any>>)
                val active = snapshot.getBoolean("sessionActive") ?: false
                val start = snapshot.getLong("sessionStart") ?: 0L
                val sleepPending = snapshot.getBoolean("sleepPending") ?: false
                val sleepTarget = snapshot.getLong("sleepTarget") ?: 0L
                val sleepStart = snapshot.getLong("sleepStart") ?: 0L
                onChange(RoutineState(items, active, start, sleepPending, sleepTarget, sleepStart))
            } else {
                onChange(RoutineState())
            }
        }
    }

    fun getOnce(onResult: (List<RoutineItem>) -> Unit) {
        docRef.get()
            .addOnSuccessListener { snapshot ->
                @Suppress("UNCHECKED_CAST")
                val items = parseItems(snapshot.get("items") as? List<Map<String, Any>>)
                onResult(items)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun saveItems(items: List<RoutineItem>) {
        val rawItems = items.map {
            mapOf("id" to it.id, "label" to it.label, "offsetMin" to it.offsetMin, "vibrate" to it.vibrate)
        }
        docRef.set(mapOf("items" to rawItems), SetOptions.merge())
    }

    fun startSleep(targetTs: Long) {
        docRef.set(
            mapOf(
                "sleepPending" to true,
                "sleepTarget" to targetTs,
                "sleepStart" to System.currentTimeMillis(),
                "sessionActive" to false
            ),
            SetOptions.merge()
        )
    }

    fun cancelSleep() {
        docRef.set(
            mapOf("sleepPending" to false, "sleepTarget" to 0L, "sleepStart" to 0L),
            SetOptions.merge()
        )
    }

    fun startSession(startTs: Long) {
        docRef.set(
            mapOf(
                "sessionActive" to true,
                "sessionStart" to startTs,
                "sleepPending" to false
            ),
            SetOptions.merge()
        )
    }

    fun resetSession() {
        docRef.set(
            mapOf(
                "sessionActive" to false,
                "sessionStart" to 0L,
                "sleepPending" to false,
                "sleepTarget" to 0L,
                "sleepStart" to 0L
            ),
            SetOptions.merge()
        )
    }
}
