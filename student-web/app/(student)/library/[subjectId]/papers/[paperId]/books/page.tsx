import {BooksPage} from '@/components/student-pages';export default async function Page({params}:{params:Promise<{subjectId:string;paperId:string}>}){const p=await params;return <BooksPage {...p}/>}
