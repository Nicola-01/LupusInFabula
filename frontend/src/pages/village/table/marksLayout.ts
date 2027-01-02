// Boxes of the marks on a 44px token, in px from its top-left corner (the token is 0..44). SeatMarks.tsx places them
// from here, and marksLayout.test.ts checks that none overlaps another or the vote badge or the name.

export type Box = { x: number; y: number; w: number; h: number };

const box = (x: number, y: number, w: number, h: number): Box => ({ x, y, w, h });

export const BOX = {
  vote: box(-8, -8, 24, 24), // the vote badge (Seat.tsx, table.css .tbl-badge-votes)
  charm: box(-24, -12, 14, 14), // the piper's note
  coin: box(-32, 2, 22, 22), // the gambler's coin
  gavel: box(-22, 24, 22, 22), // the hangman's gavel
  points: box(-48, 62, 49, 18), // the vulture's pill, up to 3 feathers
  watched: box(34, -12, 22, 22), // the eye or the footprints
  mask: box(31, 10, 30, 30), // the disguise, over the top half of the role card (card: x 32..60, y 17..56)
  name: box(-8, 46, 60, 14), // the name, centred under the token, up to 60px wide
};
