import Image from 'next/image';
import Link from 'next/link';
export function Brand({compact=false}:{compact?:boolean}){return <Link href="/" className="brand"><Image src="/brand/hsc-academic-logo.svg" alt="HSC Academic Solution" width={42} height={42}/>{!compact&&<span><b>HSC Academic</b><small>Solution</small></span>}</Link>}
