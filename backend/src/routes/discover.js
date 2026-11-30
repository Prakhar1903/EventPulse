import { Router } from 'express';

export const discoverRouter = Router();

export const CURATED_EVENT_TEMPLATES = [
  {
    id: "disc-001",
    title: "Smart India Hackathon 2026",
    organizer: "Ministry of Education & AICTE",
    category: "hackathon",
    deadlineOffsetDays: 10,
    eventStartOffsetDays: 25,
    venue: "Nationwide Nodal Centers & Online",
    applyUrl: "https://www.sih.gov.in",
    tags: ["AI/ML", "Web Dev", "Cloud", "National"],
    description: "World's biggest open innovation hackathon for students addressing real-world problem statements.",
    source: "curated"
  },
  {
    id: "disc-002",
    title: "Google Summer of Code 2027",
    organizer: "Google Open Source",
    category: "hackathon",
    deadlineOffsetDays: 18,
    eventStartOffsetDays: 45,
    venue: "Remote / Online",
    applyUrl: "https://summerofcode.withgoogle.com",
    tags: ["Open Source", "Python", "Mobile", "Web Dev"],
    description: "Global stipend program introducing post-secondary students into open-source software development.",
    source: "curated"
  },
  {
    id: "disc-003",
    title: "ICPC Asia West Regional Contest 2026",
    organizer: "International Collegiate Programming Contest",
    category: "contest",
    deadlineOffsetDays: 8,
    eventStartOffsetDays: 15,
    venue: "IIT Kanpur Campus",
    applyUrl: "https://icpc.global",
    tags: ["Competitive Programming", "C++", "Algorithms"],
    description: "The premier global collegiate algorithmic programming competition for top university teams.",
    source: "curated"
  },
  {
    id: "disc-004",
    title: "MLH Global Hack Week 2026",
    organizer: "Major League Hacking",
    category: "hackathon",
    deadlineOffsetDays: 4,
    eventStartOffsetDays: 6,
    venue: "Discord / Online",
    applyUrl: "https://globalhackweek.mlh.io",
    tags: ["Web Dev", "AI/ML", "Design", "Beginner Friendly"],
    description: "Week-long beginner-friendly hacker festival featuring mini-hacks, talks, and swag giveaways.",
    source: "curated"
  },
  {
    id: "disc-005",
    title: "AWS Cloud & GenAI Hands-on Workshop",
    organizer: "Amazon Web Services Student Community",
    category: "workshop",
    deadlineOffsetDays: 3,
    eventStartOffsetDays: 5,
    venue: "Online via AWS Chime",
    applyUrl: "https://aws.amazon.com/developer/community/students",
    tags: ["Cloud", "AI/ML", "DevOps"],
    description: "Build, deploy, and scale Bedrock-powered generative AI apps with free AWS cloud credits.",
    source: "curated"
  },
  {
    id: "disc-006",
    title: "Codeforces Round #980 (Div. 2)",
    organizer: "Codeforces",
    category: "contest",
    deadlineOffsetDays: 2,
    eventStartOffsetDays: 2,
    eventStartExtraMs: 3600000,
    venue: "Codeforces Online Platform",
    applyUrl: "https://codeforces.com/contests",
    tags: ["Competitive Programming", "Algorithms", "Math"],
    description: "Rated 2-hour algorithmic competition for division 2 coders worldwide.",
    source: "curated"
  },
  {
    id: "disc-007",
    title: "Microsoft Imagine Cup 2027",
    organizer: "Microsoft",
    category: "hackathon",
    deadlineOffsetDays: 20,
    eventStartOffsetDays: 60,
    venue: "Microsoft Reactor & Online",
    applyUrl: "https://imaginecup.microsoft.com",
    tags: ["AI/ML", "Cloud", "Sustainability", "Startup"],
    description: "Global student tech startup challenge with $100K grand prize and mentorship from Satya Nadella.",
    source: "curated"
  },
  {
    id: "disc-008",
    title: "ETHIndia 2026 Web3 Hackathon",
    organizer: "Devfolio & ETHGlobal",
    category: "hackathon",
    deadlineOffsetDays: 12,
    eventStartOffsetDays: 30,
    venue: "KTPO, Bengaluru",
    applyUrl: "https://ethindia.co",
    tags: ["Web3", "Blockchain", "Web Dev"],
    description: "Asia's largest Ethereum hackathon bringing together 2,000+ top developers and blockchain researchers.",
    source: "curated"
  },
  {
    id: "disc-009",
    title: "Atlassian University Internship & Placement Drive",
    organizer: "Atlassian Campus Hiring",
    category: "placement",
    deadlineOffsetDays: 6,
    eventStartOffsetDays: 14,
    venue: "Online Assessment (HackerRank)",
    applyUrl: "https://www.atlassian.com/company/careers/students",
    tags: ["Placement", "Java", "Cloud", "Distributed Systems"],
    description: "Software Engineer Intern & Graduate roles with competitive remuneration and hybrid work.",
    source: "curated"
  },
  {
    id: "disc-010",
    title: "NVIDIA Deep Learning Institute (DLI) Workshop",
    organizer: "NVIDIA DLI University Ambassador",
    category: "workshop",
    deadlineOffsetDays: 5,
    eventStartOffsetDays: 9,
    venue: "Virtual Lab via GPU Cloud",
    applyUrl: "https://www.nvidia.com/en-us/training",
    tags: ["AI/ML", "Python", "GPU", "Certification"],
    description: "Hands-on fundamentals of deep learning with free GPU cloud access and NVIDIA certificate.",
    source: "curated"
  },
  {
    id: "disc-011",
    title: "CyberDefenders National CTF 2026",
    organizer: "Nullcon Cybersecurity Community",
    category: "contest",
    deadlineOffsetDays: 7,
    eventStartOffsetDays: 11,
    venue: "Online CTF Platform",
    applyUrl: "https://cyberdefenders.org",
    tags: ["Cybersecurity", "Reverse Engineering", "Web Security"],
    description: "24-hour jeopardy-style capture the flag contest testing web security, cryptography, and forensics.",
    source: "curated"
  },
  {
    id: "disc-012",
    title: "Google Solution Challenge 2027",
    organizer: "Google Developer Student Clubs",
    category: "hackathon",
    deadlineOffsetDays: 22,
    eventStartOffsetDays: 50,
    venue: "Online Submission",
    applyUrl: "https://developers.google.com/community/gdsc-solution-challenge",
    tags: ["Mobile", "Flutter", "AI/ML", "Cloud"],
    description: "Build a solution using Google technologies for one or more of the United Nations 17 Sustainable Development Goals.",
    source: "curated"
  },
  {
    id: "disc-013",
    title: "LeetCode Biweekly Coding Championship",
    organizer: "LeetCode Contest Team",
    category: "contest",
    deadlineOffsetDays: 3,
    eventStartOffsetDays: 3,
    eventStartExtraMs: 7200000,
    venue: "LeetCode Online",
    applyUrl: "https://leetcode.com/contest",
    tags: ["Competitive Programming", "Data Structures"],
    description: "90-minute competitive coding contest with 4 algorithmic problems ranging from easy to hard.",
    source: "curated"
  },
  {
    id: "disc-014",
    title: "Goldman Sachs Engineering Campus Hiring 2027",
    organizer: "Goldman Sachs University Relations",
    category: "placement",
    deadlineOffsetDays: 9,
    eventStartOffsetDays: 18,
    venue: "Online Aptitude & Tech Round",
    applyUrl: "https://www.goldmansachs.com/careers/students",
    tags: ["Placement", "FinTech", "C++", "Java"],
    description: "Pre-placement offers and summer engineering analyst opportunities for pre-final and final year students.",
    source: "curated"
  },
  {
    id: "disc-015",
    title: "TechCrunch Global Student Career Fair 2027",
    organizer: "TechCrunch Talent Network",
    category: "career_fair",
    deadlineOffsetDays: 15,
    eventStartOffsetDays: 28,
    venue: "Virtual Booths & Hopin",
    applyUrl: "https://techcrunch.com/events",
    tags: ["Startup", "Open Source", "Design", "Product"],
    description: "Virtual hiring fair connecting university talent directly with 100+ high-growth tech startups.",
    source: "curated"
  }
];

export function buildCuratedEvents(nowMs = Date.now()) {
  const DAY_MS = 24 * 3600 * 1000;
  return CURATED_EVENT_TEMPLATES.map(({ deadlineOffsetDays, eventStartOffsetDays, eventStartExtraMs = 0, ...rest }) => ({
    ...rest,
    registrationDeadlineIso: new Date(nowMs + deadlineOffsetDays * DAY_MS).toISOString(),
    eventStartIso: new Date(nowMs + eventStartOffsetDays * DAY_MS + eventStartExtraMs).toISOString()
  }));
}

export const CURATED_EVENTS = buildCuratedEvents();

discoverRouter.get('/', (req, res) => {
  const { tags, category, page = 1, limit = 20 } = req.query;

  let results = buildCuratedEvents();

  if (category && category !== 'all') {
    results = results.filter(e => e.category.toLowerCase() === category.toLowerCase());
  }

  // Interest-tag ranking: items matching more user tags rank higher
  if (tags) {
    const userTags = tags.split(',').map(t => t.trim().toLowerCase()).filter(Boolean);
    results.sort((a, b) => {
      const matchA = a.tags.filter(t => userTags.includes(t.toLowerCase())).length;
      const matchB = b.tags.filter(t => userTags.includes(t.toLowerCase())).length;
      return matchB - matchA;
    });
  }

  const pageNum = Math.max(1, parseInt(page, 10) || 1);
  const limitNum = Math.min(100, Math.max(1, parseInt(limit, 10) || 20));
  const start = (pageNum - 1) * limitNum;
  const paginated = results.slice(start, start + limitNum);

  res.json({
    success: true,
    events: paginated
  });
});
