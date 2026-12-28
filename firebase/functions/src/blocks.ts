// L-u8 (D-038): bloquear usuarios, parte del servidor (plan social-l-lanzamiento.md, u8; docs/social 04 §2).
//
// blockUser (callable): con sesión y {uid}. El uid sale de los datos (a quién bloquear) y el bloqueador SIEMPRE de la
// sesión. Sea amigo, solicitante en cualquiera de las dos direcciones o un desconocido:
//   1. borra la amistad en los dos lados y el espejo RTDB friends/;
//   2. borra las dos solicitudes (me_uid y uid_me);
//   3. después, borra de la bandeja de quien bloquea los avisos con from == uid (en este orden: los avisos se escriben
//      en transacciones que leen la amistad o la solicitud, así que tras 1 y 2 no vuelve ninguno de los ya enviados);
//   4. por último escribe blocks/{me}/blocked/{uid} con since (hora del servidor), handle, displayName y avatarColor
//      (cadenas vacías si el perfil ya no existe) y responde {status:'blocked'}. En ese mismo lote vuelve a borrar las
//      dos solicitudes y el aviso request_{uid}: hasta que existe el bloqueo, las reglas aún dejan enviar una nueva.
// El documento de bloqueo va al final: si algo falla a medias no existe y repetir la llamada termina el trabajo.
// Repetir con el bloqueo ya hecho responde igual y no cambia nada más. Desbloquear es borrar ese documento (el
// dueño, por las reglas). Al bloqueado no se le avisa: su solicitud simplemente falla (reglas de friendRequests).
// Solo se cierra crear solicitudes y se borra la amistad: la carrera rara en la que una solicitud ya aceptada o una
// invitación canjeada devuelve la amistad tras bloquear se acepta (decisión del usuario, plan u8).
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { callableOptions } from "./callable";
import * as logger from "firebase-functions/logger";
import { initializeApp, getApps } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { getDatabase } from "firebase-admin/database";

if (getApps().length === 0) {
  initializeApp();
}

/** Formato de un uid de Firebase Auth: 1-128 caracteres sin '/'. */
const UID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;

export interface BlockUserResult {
  status: "blocked";
}

/** Valida {uid} y devuelve el uid a bloquear. Lanza HttpsError sin tocar nada. */
export function parseBlockUid(data: unknown, me: string): string {
  const uid = (data as { uid?: unknown } | null | undefined)?.uid;
  if (typeof uid !== "string" || !UID_PATTERN.test(uid)) {
    throw new HttpsError("invalid-argument", "uid tiene que ser un uid.");
  }
  if (uid === me) {
    throw new HttpsError("invalid-argument", "No puedes bloquearte a ti mismo.");
  }
  return uid;
}

export const blockUser = onCall(callableOptions, async (request): Promise<BlockUserResult> => {
  const me = request.auth?.uid;
  if (!me) {
    throw new HttpsError("unauthenticated", "Hace falta una sesión para bloquear a alguien.");
  }
  const uid = parseBlockUid(request.data, me);
  const db = getFirestore();
  const blockRef = db.collection("blocks").doc(me).collection("blocked").doc(uid);

  if ((await blockRef.get()).exists) {
    logger.info("blockUser: ya bloqueado", { me, uid });
    return { status: "blocked" };
  }

  // Borrar un documento que no existe no falla: amistad completa, de un solo lado o ninguna, da igual.
  const batch = db.batch();
  batch.delete(db.collection("users").doc(me).collection("friends").doc(uid));
  batch.delete(db.collection("users").doc(uid).collection("friends").doc(me));
  batch.delete(db.collection("friendRequests").doc(`${me}_${uid}`));
  batch.delete(db.collection("friendRequests").doc(`${uid}_${me}`));
  await batch.commit();
  // La bandeja se lee después de ese lote: leída antes, un aviso escrito entre medias se quedaría.
  const inbox = await db.collection("users").doc(me).collection("inbox").where("from", "==", uid).get();
  // En lotes: el tope de un lote es 500 operaciones.
  for (let i = 0; i < inbox.docs.length; i += 400) {
    const notices = db.batch();
    inbox.docs.slice(i, i + 400).forEach((d) => notices.delete(d.ref));
    await notices.commit();
  }
  await getDatabase().ref().update({ [`friends/${me}/${uid}`]: null, [`friends/${uid}/${me}`]: null });

  const profile = await db.collection("profiles").doc(uid).get();
  // handle/displayName vacíos si no hay perfil; avatarColor es el índice de color (número) y, sin perfil,
  // 0 (el cliente exige un número para listar el bloqueo y poder desbloquearlo).
  const str = (field: string): string => {
    const v = profile.exists ? profile.get(field) : undefined;
    return typeof v === "string" ? v : "";
  };
  const colorValue = profile.exists ? profile.get("avatarColor") : undefined;
  const color = typeof colorValue === "number" ? colorValue : 0;
  // Todo o nada: una solicitud creada antes de este lote se borra aquí; después, las reglas la deniegan.
  const closing = db.batch();
  closing.delete(db.collection("friendRequests").doc(`${me}_${uid}`));
  closing.delete(db.collection("friendRequests").doc(`${uid}_${me}`));
  closing.delete(db.collection("users").doc(me).collection("inbox").doc(`request_${uid}`));
  closing.set(blockRef, {
    since: FieldValue.serverTimestamp(),
    handle: str("handle"),
    displayName: str("displayName"),
    avatarColor: color,
  });
  await closing.commit();
  logger.info("blockUser: bloqueado", { me, uid });
  return { status: "blocked" };
});
