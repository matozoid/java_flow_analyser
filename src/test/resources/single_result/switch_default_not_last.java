void x() {
    switch (a) {
        case 1:
            a = 1;
            break;
        default:
            a = 2;
        case 2:
            a = 3;
    }
}
/* expected:
1    START  -> 3
3    CHOICE -> 8 or 4 (cond: 3:14)
8    CHOICE -> 7 or 9 (cond: 8:14)
4    STEP   -> 5
7    STEP   -> 9
9    STEP   -> end
5    BREAK  -> end
*/