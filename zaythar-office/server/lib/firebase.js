// Office agent memory is not scoped to an authenticated Firebase UID yet.
// Fail closed: never read or write shared global Firestore agent documents.
// Re-enable only after the server verifies Firebase ID tokens and derives the
// owner UID from verified claims for every memory operation.
export const firebaseReady = () => false;

export async function syncAgentToFirebase() {
  return false;
}

export async function loadAgentFromFirebase() {
  return null;
}
