// U3.1 (social-pulido-final.md): el espejo RTDB friends/{a}/{b}, que es lo que abre status/ a los amigos, sale SIEMPRE de
// la verdad de Firestore (los dos documentos users/{x}/friends/{y}) y nunca se escribe a ciegas.
//
// reconcilePair lee los dos documentos, pone o quita los dos caminos y vuelve a leer: si algo cambió entre medias
// (aceptar cruzado con eliminar o bloquear), repite. Así, de dos ejecuciones a la vez, la que escribe la última
// comprueba después de escribir y deja lo correcto: quien ya no es amigo no se queda leyendo la presencia.
//
// Lo llaman en línea aceptar, eliminar y bloquear (para que se note al momento), y además onFriendshipWritten, con
// retry, por cada documento de amistad que se escribe o se borra: si la Function cae antes de escribir el espejo, o RTDB
// falla, lo repara el reintento.
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import * as logger from "firebase-functions/logger";
import { initializeApp, getApps } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { getDatabase } from "firebase-admin/database";

if (getApps().length === 0) {
  initializeApp();
}

/** Vueltas como mucho; si la pareja sigue cambiando se lanza y el trigger lo reintenta. */
const MAX_ROUNDS = 5;

/** ¿Son amigos según Firestore? Hacen falta los dos lados: uno solo es una amistad fantasma. */
export async function areFriends(a: string, b: string): Promise<boolean> {
  const users = getFirestore().collection("users");
  const [ab, ba] = await getFirestore().getAll(
    users.doc(a).collection("friends").doc(b),
    users.doc(b).collection("friends").doc(a),
  );
  return ab.exists && ba.exists;
}

/** Deja friends/{a}/{b} y friends/{b}/{a} de RTDB como diga Firestore. Devuelve si son amigos. Lanza si RTDB falla. */
export async function reconcilePair(a: string, b: string): Promise<boolean> {
  let friends = await areFriends(a, b);
  for (let round = 0; round < MAX_ROUNDS; round++) {
    const value = friends ? true : null;
    await getDatabase().ref().update({ [`friends/${a}/${b}`]: value, [`friends/${b}/${a}`]: value });
    const now = await areFriends(a, b);
    if (now === friends) {
      return friends;
    }
    friends = now;
  }
  throw new Error("reconcilePair: la amistad no deja de cambiar");
}

export const onFriendshipWritten = onDocumentWritten(
  { document: "users/{uid}/friends/{friend}", region: "europe-west1", retry: true },
  async (event) => {
    const { uid, friend } = event.params;
    const friends = await reconcilePair(uid, friend);
    logger.info("onFriendshipWritten: espejo al día", { uid, friend, friends });
  },
);
